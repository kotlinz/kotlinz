# Data types

All data types live in `com.github.kotlinz.kotlinz.data.<name>` (for example `data.maybe.Maybe`,
`data.trying.Try`, `data.listk.ListK`). The full instance matrix is in [Type classes](type-classes/README.md#coverage);
this page shows how to construct and use each type. Monad transformers, comonads and category-theory constructs
have their own guides: [Monad transformers](transformers.md), [Comonads](comonads.md),
[Category theory](category-theory.md).

| Group | Types |
|---|---|
| [Optional values and errors](#optional-values-and-errors) | `Identity`, `Maybe`, `Either`, `Try`, `Validated`, `Ior` |
| [Laziness and effects](#laziness-and-effects) | `Eval`, `IO`, `Function0` |
| [Environment, output and state](#environment-output-and-state) | `Reader`, `Writer`, `State`, `IndexedState`, `RWS`, `Cont`, `Select` |
| [Collections and products](#collections-and-products) | `ListK`, `NonEmptyList`, `Tuple2`, `Twin`, `Const` |
| [Functions](#functions) | `Function1`, `Kleisli`, `Predicate`, `Comparison`, `Equivalence`, `Op` |
| [Functor combinators](#functor-combinators) | `Compose`, `Product`, `Coproduct` |

More data types have their own pages: [Data structures](data-structures.md) (`LazyList`, `Chain`, `Tree`,
`NonEmptySet`, `NonEmptyMap`, `ListZipper`), [Effects](effects.md) (`Resource`, `Ref`, `Parser`, `Gen`, `Logic`),
[Automata and folds](automata.md) (`Moore`, `Mealy`, `Fold`, `Cokleisli`) and [Optics](optics.md).

Most types in this page also provide [`Eq`, `Order`, `Show` and `Hash`](type-classes/eq-order-show-hash.md)
instances through companion factories such as `Maybe.eq(Int.eq)`, and implement `equals`, `hashCode` and
`toString` in Kotlin data-class style (`Just(value=1)`, `Left(value=e)`).

Unless noted otherwise, every monad below supports `fmap` / `ap` / `bind` as members and `pure`, `join`, `fx`,
`liftA*` and `liftM*` on its companion.

## Optional values and errors

### Identity

The trivial wrapper. Useful as the base monad of a transformer and as the simplest instance of almost every class
(`Monad`, `Traversable`, `Traversable1`, `Comonad`, `MonadZip`, `MonadRec`, `MonadFix`, `Distributive`,
`Representable`).

```kotlin
import com.github.kotlinz.kotlinz.data.identity.Identity

check((Identity(20) bind { Identity(it + 1) } fmap { it * 2 }) == Identity(42))
check(Identity(1).extract() == 1)
```

### Maybe

`Maybe.Just(value)` or `Maybe.None()`. `Monad`, `Traversable`, `Alternative`, `MonadPlus`, `MonadFix`,
`Selective`, `Filterable` / `Witherable` and `Align` / `Zip`, with `filter`, `mapFilter`, `zip` and `align` as
members.

```kotlin
import com.github.kotlinz.kotlinz.data.maybe.Maybe

fun lookup(key: String): Maybe<Int> = mapOf("a" to 1)[key]?.let { Maybe.Just(it) } ?: Maybe.None()

check((lookup("a") fmap { it + 1 }).getOrElse(0) == 2)
check(lookup("b").getOrElse(0) == 0)
check((lookup("b") orElse lookup("a")) == Maybe.Just(1))
check((lookup("a") filter { it > 1 }) == Maybe.None<Int>())
check((lookup("a") zip Maybe.Just("x")) == Maybe.Just(Pair(1, "x")))
check(lookup("a").toString() == "Just(value=1)")
```

### Either

`Either.Left(error)` or `Either.Right(value)`, right-biased. `Monad`, `Traversable`, `MonadError<L>`, `Selective`,
`Filterable` / `Witherable` (with a `Monoid` left side), and `Bifunctor` / `Bifoldable` / `Bitraversable`.
Type arguments often need to be given explicitly because Kotlin cannot infer the unused side.

```kotlin
import com.github.kotlinz.kotlinz.data.either.Either

fun divide(a: Int, b: Int): Either<String, Int> = if (b == 0) Either.Left("division by zero") else Either.Right(a / b)

check((divide(10, 2) bind { divide(it, 5) }) == Either.Right<String, Int>(1))
check((divide(10, 0) bind { divide(it, 5) }) == Either.Left<String, Int>("division by zero"))
check((divide(1, 0) handleError { -1 }) == Either.Right<String, Int>(-1))
```

### Try

`Try.Success(value)` or `Try.Failure(throwable)`. `Try.of { ... }` catches `Exception`s. `Monad`, `Traversable`,
`MonadError<Throwable>`. Exceptions thrown inside `Try.fx` also become `Failure`.

On a `Failure`, `handleError` wraps the callback's return value in `Success`, while
`handleErrorWith` returns the callback's `Try`. If either callback throws an `Exception`,
the result is a new `Failure` that can be recovered from again. A thrown `Error` propagates.
Both methods return an existing `Success` without calling the callback.

```kotlin
import com.github.kotlinz.kotlinz.data.trying.Try

val parsed = Try.of { "42".toInt() } fmap { it + 1 }
val failed = Try.of { "x".toInt() }

check(parsed == Try.Success(43))
check(failed is Try.Failure && failed.error is NumberFormatException)
check((failed handleError { -1 }) == Try.Success(-1))
check(Try.fx<Int> { Try.pure(1).bind() / 0 } is Try.Failure)
```

### Validated

`Validated.Valid(value)` or `Validated.Invalid(error)`. An `Applicative` (not a `Monad`) that **accumulates**
errors with a `SemigroupOf<E>` dictionary or a `Class<E>` for errors implementing `Semigroup`. It is also
`Selective`, `Bifunctor`, `Bifoldable` and `Bitraversable`. Convert from / to `Either` with `toValidated()` /
`toEither()`.

```kotlin
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.data.validated.Validated
import com.github.kotlinz.kotlinz.data.validated.toValidated

data class User(val name: String, val age: Int)

val errors = SemigroupOf<List<String>> { a, b -> a + b }
fun name(s: String): Validated<List<String>, String> =
  if (s.isNotBlank()) Validated.valid(s) else Validated.invalid(listOf("name is blank"))
fun age(n: Int): Validated<List<String>, Int> =
  if (n >= 0) Validated.valid(n) else Validated.invalid(listOf("age is negative"))

val user = Validated.liftA2(errors, ::User)

check(user(name("ann"), age(30)) == Validated.valid<List<String>, User>(User("ann", 30)))
check(user(name(""), age(-1)) == Validated.invalid<List<String>, User>(listOf("name is blank", "age is negative")))
check(Either.Left<String, Int>("e").toValidated() == Validated.invalid<String, Int>("e"))
```

### Ior

Inclusive-or: `Ior.Left(a)`, `Ior.Right(b)` or `Ior.Both(a, b)`. Useful for "succeeded with warnings". It is a
`Bifunctor`, `Bifoldable` and `Bitraversable`, and the left side of `Semialign.align`. Its
`Monad` accumulates warnings from left to right. Calling `bind` on a `Left` skips the callback.
Pass a `SemigroupOf` dictionary or a `Semigroup` implementation class to `ap`, `bind`, `fx` and the lifting
helpers.

```kotlin
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.ior.bind
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf

val warnings = SemigroupOf<String> { a, b -> "$a; $b" }
fun step(n: Int): Ior<String, Int> =
  if (n > 10) Ior.both("$n is large", n) else Ior.right(n)

check(step(20).bind(warnings) { step(it * 2) } == Ior.both("20 is large; 40 is large", 40))
check(Ior.left<String, Int>("fatal").bind(warnings) { step(it) } == Ior.left<String, Int>("fatal"))
```

When [traversing](type-classes/foldable-traversable.md#traversable) a `ListK` or `Chain` with `IorMonadOf`,
the callback runs for every element from right to left. The result combines warnings in input order
up to and including the first `Left`. For example, if the results in input order are `Both("early", 1)`,
`Left("fatal")` and `Both("late", 3)`, the `warnings` dictionary above produces `Left("early; fatal")`.

## Laziness and effects

### Eval

A memoized lazy value. `Eval.now(v)` is already evaluated, and `Eval.later { ... }` defers the thunk until the first read
of `value`. If the thunk throws, the read propagates the exception and the next read evaluates the thunk again.
The first successful result is cached and returned on every subsequent read.

`Monad`, `Comonad`, `MonadRec`, `MonadFix`. Note that `bind` itself is not trampolined, so very deep `bind` chains
can still overflow the stack; use `MonadRec.tailRecM` (or `Free` interpreted into `Eval`) for unbounded loops.

```kotlin
import com.github.kotlinz.kotlinz.data.eval.Eval

var evaluations = 0
val lazyValue = Eval.later { evaluations += 1; 21 } fmap { it * 2 }
val beforeAccess = evaluations

check(beforeAccess == 0)
check(lazyValue.value == 42)
check(lazyValue.value == 42)
check(evaluations == 1)
```

### IO

A suspended side effect. Nothing runs until `unsafeRun()`, and running twice runs the effect twice.
`Monad`, `MonadError<Throwable>`, `MonadIO`.

[`unsafeRun()`](effects.md#io) uses an explicit stack to evaluate deep chains of `bind` and `fmap`.
Recursive calls to `unsafeRun()` inside a callback still use the JVM stack.

Define acquisition and release with `Resource.make`, then use `Resource.use` to create an `IO` that
acquires the resource, runs your effect, and releases the resource. See [Resource](effects.md#resource)
for examples and [Ref](effects.md#ref) for mutable references.

```kotlin
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.io.IO

val log = mutableListOf<String>()
fun say(s: String): IO<Unit> = IO { log += s }

val program = say("hello") bind { say("world") } fmap { log.size }
val beforeRun = log.toList()

check(beforeRun.isEmpty())
check(program.unsafeRun() == 2)
check(log == listOf("hello", "world"))
check(IO.raiseError<Int>(IllegalStateException("x")).attempt().unsafeRun() is Either.Left)
```

### Function0

A wrapped `() -> A` that is re-evaluated every time it is invoked (no memoization, unlike `Eval`). `Monad`,
`MonadFix`, `Comonad`.

```kotlin
import com.github.kotlinz.kotlinz.data.function.Function0

var counter = 0
val next = Function0 { counter += 1; counter }
val doubled = next fmap { it * 2 }

check(doubled() == 2)
check(doubled() == 4)
check(next.extract() == 3)
```

## Environment, output and state

These types are covered in detail, together with their type classes, in
[Errors and MTL-style classes](type-classes/mtl.md).

### Reader

A function `(R) -> A` that reads a shared environment. `Monad`, `MonadReader<R>`, `MonadFix`, `Distributive`,
`Representable<R>`. A top-level `ask<R>()` is also available.

```kotlin
import com.github.kotlinz.kotlinz.data.reader.Reader
import com.github.kotlinz.kotlinz.data.reader.ask

val port: Reader<Map<String, String>, Int> = ask<Map<String, String>>() fmap { it.getValue("port").toInt() }
check(port.run(mapOf("port" to "8080")) == 8080)
```

### Writer

`Writer<W, A>` pairs a value with accumulated output `W`. It supports `Monad` and `MonadWriter<W>`.
Pass a [`MonoidOf<W>`](monoids.md) dictionary to supply the empty log and the operation that combines logs
for any `W`, such as `List<String>`. The class-backed overloads take a `Class<W>` for a log type that
implements `Monoid<*, W>`.

Both forms expose the log dictionary through `logMonoid`. On a class-backed value, `type` returns its
log class. On a dictionary-backed value, reading `type` throws `IllegalStateException`.

```kotlin
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.writer.Writer

val logs = MonoidOf<List<String>>(emptyList()) { left, right -> left + right }
val program = Writer.fx(logs) {
  Writer.tell(logs, listOf("start")).bind()
  Writer.tell(logs, listOf("finish")).bind()
  42
}

val (value, log: List<String>) = program.run
check(value == 42)
check(log == listOf("start", "finish"))
```

The class-backed overloads also support log types such as `SumMonoid`.

```kotlin
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.data.writer.Writer

val cost = SumMonoid::class.java
val priced = Writer.writer(cost, Pair("a", SumMonoid(3))) bind { a -> Writer.writer(cost, Pair(a + "b", SumMonoid(4))) }
check(priced.run == Pair("ab", SumMonoid(7)))
```

#### Migrating from `WriterBifunctor`

For code that passed `WriterBifunctor` as a `Bifunctor<Writer.T>`, use a Writer-specific helper
that accepts `Writer<W, A>` with `W : Monoid<*, W>`. Call `writer.first(mapLog)` to map the log or
`writer.bimap(mapLog, mapValue)` to map both sides. The log mapper must return a type
`V : Monoid<*, V>`. Subsequent `bind` calls combine logs using the resulting monoid.

For generic code that only maps values, accept a `Functor<K1<Writer.T, W>>` and supply a
`WriterFunctor<W>` configured with the log class. On a concrete Writer, use `fmap` or `second`.

### State

A function `(S) -> Pair<A, S>`. `Monad`, `MonadState<S>`, `MonadRec`. Top-level `get<S>()` and `put(s)` are also
available.

```kotlin
import com.github.kotlinz.kotlinz.data.state.State

fun push(x: Int) = State.modify<List<Int>> { listOf(x) + it }
val pop: State<List<Int>, Int> = State.state { stack -> Pair(stack.first(), stack.drop(1)) }

val program = push(1) bind { push(2) } bind { pop }
check(program.run(emptyList()) == Pair(2, listOf(1)))
```

### IndexedState

`IndexedState<I, O, A>` is a state computation whose state type changes from `I` to `O`, so protocol steps can be
tracked in the type and out-of-order steps fail to compile. It is an `IxMonad` (see
[indexed monads](type-classes/functor-applicative-monad.md)), and a plain `Monad` when `I == O`. `toState()`
converts a state-preserving computation to `State`; `IndexedStateT` is the transformer version.

```kotlin
import com.github.kotlinz.kotlinz.data.indexedstate.IndexedState

val describe = IndexedState.get<Int>() bind { n -> IndexedState.put<Int, String>("n=$n") fmap { n * 2 } }
check(describe.run(21) == Pair(42, "n=21"))
check(IndexedState.modify<String, Int> { it.length }.exec("four") == 4)
```

### RWS

Reader + Writer + State in one type: a function `(R, S) -> Triple<A, S, W>`. See
[the MTL guide](type-classes/mtl.md#rws-all-three-at-once) and [fx](fx.md).

### Cont

Continuation-passing style: `Cont<R, A>` wraps `((A) -> R) -> R`. `Monad` and `MonadCont`, plus top-level `callCC`
for early exit and `eval()` for `Cont<A, A>`. Its transformer version is `ContT` ([Monad transformers](transformers.md)). `Cont` has no `fx` helper on its companion.

```kotlin
import com.github.kotlinz.kotlinz.data.cont.Cont
import com.github.kotlinz.kotlinz.data.cont.callCC
import com.github.kotlinz.kotlinz.data.cont.eval

fun safeDivide(a: Int, b: Int): Cont<String, Int> = callCC { exit ->
  if (b == 0) exit(0) bind { Cont.pure<String, Int>(it) } else Cont.pure(a / b)
}

check((Cont.pure<Int, Int>(20) bind { Cont.pure(it + 1) } fmap { it * 2 }).eval() == 42)
check(safeDivide(10, 2).run { "result $it" } == "result 5")
check(safeDivide(10, 0).run { "result $it" } == "result 0")
```

### Select

The selection monad `Select<R, A>` wraps `((A) -> R) -> A`: it picks an `A` given a way to score each candidate
by an outcome `R`. Sequencing selections lets each choice see how the rest of the computation scores it, which
solves greedy optimisation and game-playing problems. `Monad`, with `fx` (replayed, like `ListK`). `SelectT`
is the transformer version and `toSelectT()` converts.

```kotlin
import com.github.kotlinz.kotlinz.data.select.Select

fun argmax(xs: List<Int>) = Select<Int, Int> { score -> xs.maxBy(score) }

val pair = argmax(listOf(1, 2, 3)) bind { x -> argmax(listOf(1, 2, 3)) fmap { y -> Pair(x, y) } }
check(pair.run { (x, y) -> x - y } == Pair(3, 1))
```

## Collections and products

### ListK

A wrapper around `List<A>` (`ListK(list)`, `listKOf(...)`, `list.toListK()`; the list is in `.value`). `Monad`,
`Traversable`, `Alternative`, `MonadPlus`, `MonadZip`, `Filterable` / `Witherable` and `Align` / `Zip`.

`ListK.fx` and generic `Monad.fxReplay` both rerun the block for each choice, replaying previously bound
values. `ListK.fx` uses iterative depth-first replay, keeping pending branches on an explicit stack.
With `ListKMonad`, `Monad.fxReplay` recurses at each new bind, so even a long sequence of singleton
binds can overflow the JVM call stack. Use `ListK.fx` for long comprehensions (see [fx](fx.md)).

```kotlin
import com.github.kotlinz.kotlinz.data.listk.listKOf

check((listKOf(1, 2, 3) bind { listKOf(it, -it) }) == listKOf(1, -1, 2, -2, 3, -3))
check((listKOf(1, 2, 3) mzip listKOf("a", "b", "c")).value.last() == Pair(3, "c"))
check(listKOf(3, 1, 2).value.sorted() == listOf(1, 2, 3))
```

### NonEmptyList

A list with at least one element (`NonEmptyList(head, tail)`, `nonEmptyListOf(head, ...)`,
`NonEmptyList.fromList(list)` returning `null` for an empty list). `Monad`, `Traversable`, `Comonad`,
`Foldable1` / `Traversable1` (`reduceLeft`, `reduceMap` without an empty case) and `Semialign` / `Zip`. It also has
`plus`, but no `Semigroup` instance class. Its relatives `NonEmptySet` and `NonEmptyMap` are in
[Data structures](data-structures.md).

```kotlin
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf

val nel = nonEmptyListOf(1, 2) + nonEmptyListOf(3)
check(nel.toList() == listOf(1, 2, 3))
check(nel.head == 1)
check(NonEmptyList.fromList(emptyList<Int>()) == null)
check((nel fmap { it * 10 }) == nonEmptyListOf(10, 20, 30))
```

### Tuple2

A pair `Tuple2(first, second)`. It is a `Comonad`, `Foldable1` / `Traversable1` and `Bifunctor` / `Bifoldable` /
`Bitraversable`. For writer-like accumulation, pass a `MonoidOf<S>` dictionary or a monoid class to
`pure`, `join`, `fx` and the `ap` / `bind` extensions. Use `Tuple2.instance(monoid)` for generic monad code.
Convert with `toPair()` / `Pair.toTuple2()`.

```kotlin
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.data.tuple2.bind

val concat = MonoidOf("") { a, b -> a + b }
val result = Tuple2("a", 1).bind(concat) { Tuple2("b", it + 1) }
check(result == Tuple2("ab", 2))
check(result.toPair() == Pair("ab", 2))
```

### Twin

Two values of the same type, `Twin(first, second)`. `Functor` and `Representable<Boolean>`; see
[Distributive and Representable](type-classes/distributive-representable.md).

```kotlin
import com.github.kotlinz.kotlinz.data.twin.Twin

check((Twin(1, 2) fmap { it * 10 }) == Twin(10, 20))
check(Twin(1, 2).swap() == Twin(2, 1))
```

### Const

`Const<C, A>` holds a `C` and ignores `A` (a phantom type). It is a `Functor`, a `Contravariant`, and an
`Applicative` (and `Selective`) when `C` is a monoid, in which case `ap` combines the constants. This makes `traverse` with `Const`
a `foldMap`, and it powers `FreeAp.analyze`.

```kotlin
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.ap
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid

val type = SumMonoid::class.java
val counted = Const<SumMonoid, Int>(SumMonoid(2)).ap(type, Const<SumMonoid, (Int) -> String>(SumMonoid(3)))
check(counted == Const<SumMonoid, String>(SumMonoid(5)))
check((Const<String, Int>("kept") fmap { it + 1 }).value == "kept")
```

## Functions

### Function1

A wrapped `(A) -> B`, invokable with `f(a)`. It is the reader `Monad` in its output, a `Profunctor` (also
`Strong`, `Choice`, `Closed`, `Traversing` and `Cochoice`), and a
`Category` / `Arrow` (encoded with a phantom `Unit`, see [Higher-kinded types](hkt.md)). See
[Bifunctor, Profunctor and Arrow](type-classes/bifunctor-profunctor-arrow.md) for the arrow combinators.

```kotlin
import com.github.kotlinz.kotlinz.data.function.Function1

val plusEnv = Function1 { env: Int -> env + 1 } bind { a -> Function1 { env: Int -> a * env } }
check(plusEnv(3) == 12)
```

### Kleisli

`Kleisli<F, A, B>` wraps `(A) -> K1<F, B>` plus a `Monad<F>`. It is a `Category`, `Arrow`, `ArrowChoice`,
`ArrowApply`, and `ArrowLoop` when the monad has a `MonadFix`. Its dual, `Cokleisli`, is covered in
[Automata and folds](automata.md). See
[Kleisli arrows](type-classes/bifunctor-profunctor-arrow.md#kleisli-arrows).

### Predicate, Comparison, Equivalence, Op

Contravariant wrappers around `(A) -> Boolean`, `(A, A) -> Int`, `(A, A) -> Boolean` and `(A) -> R`. See
[Contravariant functors](type-classes/contravariant.md). `Comparison` converts to and from `java.util.Comparator`
with `toComparator()` / `Comparison.fromComparator(...)`.

## Functor combinators

`Compose<F, G, A>` (`F<G<A>>`), `Product<F, G, A>` (`F<A>` and `G<A>` side by side) and `Coproduct<F, G, A>`
(`F<A>` or `G<A>`) build new functors from existing ones. Their instances are created from the component
instances through companion factories.

| Combinator | Companion factories |
|---|---|
| `Compose` | `functor`, `applicative`, `applicativeOps`, `foldable`, `pure` |
| `Product` | `functor`, `applicative`, `applicativeOps`, `foldable`, `pure` |
| `Coproduct` | `functor`, `foldable`, `left`, `right`; member `fold` |

```kotlin
import com.github.kotlinz.kotlinz.data.compose.Compose
import com.github.kotlinz.kotlinz.data.coproduct.Coproduct
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKFunctor
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeFunctor
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.product.Product

val listOfMaybes = Compose(listKOf(Maybe.Just(1), Maybe.None(), Maybe.Just(3)))
val composeFunctor = Compose.functor(object : ListKFunctor {}, object : MaybeFunctor {})
val incremented = Compose.narrow(composeFunctor.fmap({ x: Int -> x + 1 }, listOfMaybes))
check(incremented.value == listKOf(Maybe.Just(2), Maybe.None(), Maybe.Just(4)))

val product = Product.pure(object : MaybeMonad {}, object : ListKMonad {}, 7)
check(product.first == Maybe.Just(7) && product.second == listKOf(7))

val either = Coproduct.left<Maybe.T, ListK.T, Int>(Maybe.Just(1))
check(either.fold({ "maybe" }, { "list" }) == "maybe")
```
