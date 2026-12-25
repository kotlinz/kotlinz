# Foldable and Traversable

This page covers `Foldable` / `Traversable`, their non-empty refinements `Foldable1` / `Traversable1`, and the
two-parameter versions `Bifoldable` / `Bitraversable`.

## Foldable

<!-- nocheck -->
```kotlin
interface Foldable<T> {
  fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<T, A>): B
  fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<T, A>): B
  fun <A> firstOrNone(v: K1<T, A>): Maybe<A>
  fun <A, B> firstMap(v: K1<T, A>, f: (A) -> Maybe<B>): Maybe<B>
  fun <A, M: Monoid<*, M>> foldMap(type: Class<M>, f: (A) -> M, v: K1<T, A>): M
  fun <A, R> foldMap(monoid: MonoidOf<R>, f: (A) -> R, v: K1<T, A>): R
  fun <A> toList(v: K1<T, A>): List<A>
  fun <A> length(v: K1<T, A>): Int
  fun <A> isEmpty(v: K1<T, A>): Boolean
}
```

Instances: `Identity`, `Maybe`, `Either<L, _>` (folds the `Right`), `Try` (folds the `Success`), `ListK`,
`NonEmptyList`, `Tuple2<S, _>`, the [data structures](../data-structures.md) `LazyList`, `Chain`, `Tree`,
`NonEmptySet`, `NonEmptyMap<K, _>` and `ListZipper`, and the combinators `Compose`, `Product`, `Coproduct`.

`foldl`, `foldr` and `foldMap` are direct members on `Identity`, `Maybe`, `Either`, `Try`, `ListK`,
`NonEmptyList`, `LazyList`, `Chain`, `Tree`, `NonEmptySet`, `NonEmptyMap` and `ListZipper`.
For `Compose`, `Product` and `Coproduct`, call them through `ComposeFoldable`, `ProductFoldable` and
`CoproductFoldable`, respectively.

`Tuple2` exposes `bifoldLeft`, `bifoldRight` and `bifoldMap` to fold both components.
Use `Tuple2Foldable1<S>` to fix the first component's type and fold only the second component:

```kotlin
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2Foldable1

val tupleFoldable = object : Tuple2Foldable1<String> {}
check(tupleFoldable.foldl(0, Int::plus, Tuple2("tag", 2)) == 2)
```

Generic code can call `toList`, `length` and `isEmpty` through a `Foldable` instance, passing the
value as an argument. The default `length` throws `ArithmeticException` if the count exceeds
`Int.MAX_VALUE`. The default `isEmpty` visits every element without counting, so it also works
for larger finite structures.

The following types also provide direct members for these operations:

| Concrete type | Direct members |
| --- | --- |
| `NonEmptyList`, `ListZipper` | `toList()` |
| `Chain`, `LazyList` | `toList()`, `isEmpty()` |

```kotlin
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.zipper.ListZipper

check(nonEmptyListOf(1, 2).toList() == listOf(1, 2))
check(ListZipper.of(1, 2).toList() == listOf(1, 2))
check(chainOf(1, 2).toList() == listOf(1, 2))
check(chainOf<Int>().isEmpty())
check(lazyListOf(1, 2).toList() == listOf(1, 2))
check(lazyListOf<Int>().isEmpty())
```

The following example calls the generic operations through `ListKFoldable`:

```kotlin
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKFoldable
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toSumMonoid
import com.github.kotlinz.kotlinz.type.Foldable

val numbers = listKOf(1, 2, 3, 4)

check(numbers.foldl(0) { acc, x -> acc + x } == 10)
check(numbers.foldr("") { x, acc -> "$x$acc" } == "1234")
check(numbers.foldMap(SumMonoid::class.java) { it.toSumMonoid() } == SumMonoid(10))
check(numbers.foldMap(StringMonoid::class.java) { it.toString().toStringMonoid() } == StringMonoid("1234"))
check(Maybe.None<Int>().foldl(42) { acc, x -> acc + x } == 42)

val foldable: Foldable<ListK.T> = object : ListKFoldable {}
check(foldable.firstOrNone(numbers) == Maybe.Just(1))
check(foldable.firstOrNone(listKOf<Int>()) == Maybe.None<Int>())
val firstEven = foldable.firstMap(numbers) { n ->
  if (n % 2 == 0) Maybe.Just(n) else Maybe.None<Int>()
}
check(firstEven == Maybe.Just(2))
check(foldable.length(numbers) == 4)
check(foldable.toList(numbers) == listOf(1, 2, 3, 4))
check(foldable.isEmpty(listKOf<Int>()))
```

`firstOrNone` returns the first element in fold order wrapped in `Maybe.Just`, or `Maybe.None` for an empty
structure. `firstMap` applies the mapper in fold order until it returns a `Maybe.Just`. If every result is
`Maybe.None`, the search returns `Maybe.None`.

The default implementations use `foldl` and visit every element, even after `firstMap` stops calling the
mapper. `ListKFoldable` and `LazyListFoldable` stop traversing as soon as they find a result. On an infinite
[`LazyList`](../data-structures.md#lazylist), `firstOrNone` forces only the first cell and `firstMap` terminates
only if it finds a match.

For a result type that implements `Monoid<*, M>`, pass its [class token](../hkt.md#passing-monoids-and-semigroups-classm)
to `foldMap` as above. For plain values such as `Int`, pass a
[`MonoidOf` dictionary](../monoids.md#first-class-dictionaries-monoidof-and-semigroupof) instead.
It supplies the initial value and the operation that combines mapped values from left to right.

```kotlin
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf

val sum = MonoidOf(0) { a: Int, b: Int -> a + b }
check(listKOf(1, 2, 3).foldMap(sum) { it } == 6)
check(listKOf<Int>().foldMap(sum) { it } == 0)
```

The default `toList` uses `buildList` and appends each element once in the order visited by `foldl`.
Each append takes amortized O(1) time, so building the list takes O(n) time for n visited elements.
The total cost also includes the instance's `foldl` traversal.

## Traversable

<!-- nocheck -->
```kotlin
interface Traversable<T>: Functor<T>, Foldable<T> {
  fun <G, A, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>, v: K1<T, A>): K1<G, K1<T, B>>
  fun <G, A> sequence(applicative: Applicative<G>, v: K1<T, K1<G, A>>): K1<G, K1<T, A>>
}
```

`traverse` maps every element to an effect and combines the effects with the given `Applicative`, turning
"a list of results" inside out into "a result of a list". Instances: `Identity`, `Maybe`, `Either<L, _>`, `Try`,
`ListK`, `NonEmptyList`, `Tuple2<S, _>`, `LazyList`, `Chain`, `Tree`, `NonEmptyMap<K, _>`, `ListZipper`.
Most of these types expose `traverse` as a member and `sequence` on the companion. Types that are never empty are also
[`Traversable1`](#foldable1-and-traversable1), and `Maybe`, `ListK`, `LazyList`, `Chain` and `Either` are also
[`Witherable`](align-filterable.md#filterable-and-witherable). Its `wither` method combines effectful traversal
and filtering in a single API call. The default calls `traverse` and then maps `catMaybes` over the resulting
effect.

The applicative determines how the results combine. `Maybe` returns `None` if any element returns `None`.
`Either` returns the first `Left` in the traversal's sequencing order. `Validated` collects every error,
and `ListK` produces every combination.

`ListK.traverse` uses a strict right fold, so it invokes the callback for every element from the last to the
first. Short-circuiting with `Maybe` or `Either` applies to the combined result. For example, the `Either` callback
below runs on `"y"`, `"x"` and `"1"` in that order, and the result is `Left("bad: x")` because `"x"` is the first
failure in input order.

A successful result preserves input order. With `IOMonad`, callbacks still run right to left to build the
`IO` values. When the combined `IO` runs, it executes the returned effects left to right. For input
`[1, 2, 3]`, logging in the callback records `[3, 2, 1]`, and logging inside the returned `IO` records `[1, 2, 3]`
when the combined effect runs.

```kotlin
import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.either.EitherMonad
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative

fun parse(s: String): Maybe<Int> = s.toIntOrNull()?.let { Maybe.Just(it) } ?: Maybe.None()

val maybe = object : MaybeApplicative {}
check(Maybe.narrow(listKOf("1", "2", "3").traverse(maybe, ::parse)) == Maybe.Just(listKOf(1, 2, 3)))
check(Maybe.narrow(listKOf("1", "x", "3").traverse(maybe, ::parse)) == Maybe.None<ListK<Int>>())

val either = object : EitherMonad<String> {}
val firstError = listKOf("1", "x", "y").traverse(either) { s ->
  s.toIntOrNull()?.let { Either.Right<String, Int>(it) } ?: Either.Left("bad: $s")
}
check(Either.narrow(firstError) == Either.Left<String, ListK<Int>>("bad: x"))

check(ListK.sequence(maybe, listKOf(Maybe.Just(1), Maybe.Just(2))) == Maybe.Just(listKOf(1, 2)))
check(ListK.sequence(object : ListKApplicative {}, listKOf(listKOf(1, 2), listKOf(3))) == listKOf(listKOf(1, 3), listKOf(2, 3)))
```

### Sequencing a `NonEmptyMap` or `ListZipper`

Both types can sequence effects by passing the identity callback `{ it }` to their `traverse` member with an
`Applicative`. Neither companion provides `sequence`. Of the two companions, only `NonEmptyMap` provides
`sequence1`, which requires an `Apply`.

```kotlin
import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.nonemptymap.NonEmptyMap
import com.github.kotlinz.kotlinz.data.nonemptymap.nonEmptyMapOf
import com.github.kotlinz.kotlinz.data.zipper.ListZipper

val maybe = object : MaybeApplicative {}

val map = nonEmptyMapOf<String, K1<Maybe.T, Int>>("a" to Maybe.Just(1), "b" to Maybe.Just(2))
val expectedMap = Maybe.Just(nonEmptyMapOf("a" to 1, "b" to 2))
check(Maybe.narrow(map.traverse(maybe) { it }) == expectedMap)
check(Maybe.narrow(NonEmptyMap.sequence1(maybe, map)) == expectedMap)

val zipper = ListZipper.of(Maybe.Just(1), Maybe.Just(2)).end()
check(Maybe.narrow(zipper.traverse(maybe) { it }) == Maybe.Just(ListZipper.of(1, 2).end()))
```

### Accumulating errors with `Validated`

Traversing with `ValidatedApplicative` combines all failures into one error value using a `Semigroup` class for
the error type.

```kotlin
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.listk.toListK
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.validated.Validated
import com.github.kotlinz.kotlinz.data.validated.ValidatedApplicative

val validated = object : ValidatedApplicative<ListMonoid> { override val type = ListMonoid::class.java }

fun parseAll(input: List<String>) = Validated.narrow(input.toListK().traverse(validated) { s ->
  s.toIntOrNull()?.let { Validated.valid<ListMonoid, Int>(it) } ?: Validated.invalid(ListMonoid(listOf("bad: $s")))
})

check(parseAll(listOf("1", "2")) == Validated.valid<ListMonoid, ListK<Int>>(listKOf(1, 2)))
check(parseAll(listOf("1", "x", "y")) == Validated.invalid<ListMonoid, ListK<Int>>(ListMonoid(listOf("bad: x", "bad: y"))))
```

### Type inference caveat

`traverse` returns `K1<G, K1<T, B>>`; wrap the result with the outer type's `narrow` (`Maybe.narrow`,
`Either.narrow`, ...) to get a concrete value. The inner value is still typed `K1<T, B>`, but it *is* a `ListK<B>`
(or whatever `T` is), so equality checks against concrete values work as shown above.

## Foldable1 and Traversable1

<!-- nocheck -->
```kotlin
interface Foldable1<T>: Foldable<T> {
  fun <A> reduceLeft(f: (A, A) -> A, v: K1<T, A>): A
  fun <A> reduceRight(f: (A, A) -> A, v: K1<T, A>): A
  fun <A, S: Semigroup<*, S>> reduceMap(type: Class<S>, f: (A) -> S, v: K1<T, A>): S
  fun <A, R> reduceMap(semigroup: SemigroupOf<R>, f: (A) -> R, v: K1<T, A>): R
  fun <A> head(v: K1<T, A>): A
  fun <A> last(v: K1<T, A>): A
}
interface Traversable1<T>: Traversable<T>, Foldable1<T> {
  fun <G, A, B> traverse1(apply: Apply<G>, f: (A) -> K1<G, B>, v: K1<T, A>): K1<G, K1<T, B>>
  fun <G, A> sequence1(apply: Apply<G>, v: K1<T, K1<G, A>>): K1<G, K1<T, A>>
}
```

A structure that always holds at least one element can be folded without an initial value (into a `Semigroup`
instead of a `Monoid`) and traversed with an [`Apply`](functor-applicative-monad.md#apply-and-flatmap), an
applicative without `pure`. Instances: `Identity`, `NonEmptyList`, `Tuple2<S, _>`, `Tree`, `NonEmptyMap<K, _>`,
`ListZipper` (both), and `NonEmptySet` (`Foldable1` only). `NonEmptyList` and `Tree` expose `reduceLeft`,
`reduceMap` and `traverse1` as members.

Use `reduceMap` with a `SemigroupOf<R>` to map elements directly to values of type `R` and combine them
from left to right. The first mapped value starts the reduction, so a singleton never calls `combine`.
The overload that takes `Class<S>` maps elements to a `Semigroup` implementation with a public no-arg
constructor. See [first-class dictionaries](../monoids.md#first-class-dictionaries-monoidof-and-semigroupof)
for how to define a `SemigroupOf`.

```kotlin
import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyListTraversable1
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2Functor
import com.github.kotlinz.kotlinz.type.applicative.Apply

check(nonEmptyListOf(1, 2, 3).reduceLeft { a, b -> a - b } == -4)
check(nonEmptyListOf(1, 2).reduceMap(StringMonoid::class.java) { StringMonoid("$it") } == StringMonoid("12"))
val concatenate = SemigroupOf<String> { left, right -> left + right }
check(nonEmptyListOf(1, 2, 3).reduceMap(concatenate) { "[$it]" } == "[1][2][3]")

val instance = object : NonEmptyListTraversable1 {}
check(instance.reduceRight({ a, b -> a - b }, nonEmptyListOf(1, 2, 3)) == 2)
check(instance.last(nonEmptyListOf(1, 2, 3)) == 3)

// A log over String concatenation: an Apply with no `pure`, so it cannot traverse a possibly empty list.
object Log : Apply<K1<Tuple2.T, String>>, Tuple2Functor<String> {
  override fun <A, B> ap(f: K1<K1<Tuple2.T, String>, (A) -> B>, v: K1<K1<Tuple2.T, String>, A>): Tuple2<String, B> {
    val tf = Tuple2.narrow(f)
    val tv = Tuple2.narrow(v)
    return Tuple2(tf.first + tv.first, tf.second(tv.second))
  }
}

val logged = nonEmptyListOf(1, 2, 3).traverse1(Log) { n -> Tuple2("[$n]", n * 2) }
check(logged == Tuple2("[1][2][3]", nonEmptyListOf(2, 4, 6)))
```

## Bifoldable and Bitraversable

<!-- nocheck -->
```kotlin
interface Bifoldable<T> {
  fun <A, B, C> bifoldLeft(initial: C, f: (C, A) -> C, g: (C, B) -> C, v: K2<T, A, B>): C
  fun <A, B, C> bifoldRight(initial: C, f: (A, C) -> C, g: (B, C) -> C, v: K2<T, A, B>): C
  fun <A, B, M: Monoid<*, M>> bifoldMap(type: Class<M>, f: (A) -> M, g: (B) -> M, v: K2<T, A, B>): M
  fun <A, B, M> bifoldMap(monoid: MonoidOf<M>, f: (A) -> M, g: (B) -> M, v: K2<T, A, B>): M
}
interface Bitraversable<T>: Bifunctor<T>, Bifoldable<T> {
  fun <G, A, B, C, D> bitraverse(applicative: Applicative<G>, f: (A) -> K1<G, C>, g: (B) -> K1<G, D>, v: K2<T, A, B>): K1<G, K2<T, C, D>>
  fun <G, A, B> bisequence(applicative: Applicative<G>, v: K2<T, K1<G, A>, K1<G, B>>): K1<G, K2<T, A, B>>
}
```

The two-parameter versions fold or traverse *both* sides of a [`Bifunctor`](bifunctor-profunctor-arrow.md#bifunctor).
Instances: `Either`, `Ior`, `Tuple2`, `Validated`. `bifoldLeft`, `bifoldRight`, `bifoldMap` and `bitraverse` are
members; `bisequence` is on the companions.

Like `foldMap`, `bifoldMap` accepts either a `Class<M>` or a `MonoidOf<M>` dictionary.
Both mapping functions return the same result type, so a single dictionary can combine values from both sides.

```kotlin
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2

val sum = MonoidOf(0) { a: Int, b: Int -> a + b }
check(Tuple2("abc", 2).bifoldMap(sum, { it.length }, { it }) == 5)
```

For `Ior.Both` and `Tuple2`, appending each value in `bifoldLeft` and prepending each value in
`bifoldRight` both reconstruct the left-to-right component order. `bifoldLeft` invokes the left callback
(`f`) first and passes its result to the right callback (`g`). `bifoldRight` invokes `g` first and passes
its result to `f`.

```kotlin
import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2

check(Ior.both("a", 1).bifoldLeft("", { acc, a -> acc + a }, { acc, b -> "$acc$b" }) == "a1")
check(Either.Right<String, Int>(2).bifoldRight(0, { s, acc -> acc + s.length }, { n, acc -> acc + n }) == 2)
check(Tuple2("x", 2).bifoldMap(StringMonoid::class.java, { StringMonoid(it) }, { StringMonoid("$it") }) == StringMonoid("x2"))

fun parse(s: String): Maybe<Int> = s.toIntOrNull()?.let { Maybe.Just(it) } ?: Maybe.None()
val maybe = object : MaybeApplicative {}
check(Maybe.narrow(Tuple2("1", "2").bitraverse(maybe, ::parse, ::parse)) == Maybe.Just(Tuple2(1, 2)))
check(Maybe.narrow(Either.Left<String, String>("x").bitraverse(maybe, ::parse, ::parse)) == Maybe.None<Either<Int, Int>>())
val nested = Either.Right<K1<Maybe.T, Int>, K1<Maybe.T, Int>>(Maybe.Just(1))
check(Either.bisequence(maybe, nested) == Maybe.Just(Either.Right<Int, Int>(1)))
```
