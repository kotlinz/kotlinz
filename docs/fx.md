# Monad comprehension: `fx` and `fxReplay`

Chains of `bind` quickly become nested lambdas. `fx` provides Haskell `do` / Scala `for` style syntax on top of
Kotlin coroutines: inside the block, `.bind()` extracts the value of a monadic computation, and the result of the
block is wrapped with `pure`.

```kotlin
import com.github.kotlinz.kotlinz.data.maybe.Maybe

fun parse(s: String): Maybe<Int> = s.toIntOrNull()?.let { Maybe.Just(it) } ?: Maybe.None()

val sum = Maybe.fx {
  val a = parse("1").bind()
  val b = parse("2").bind()
  a + b
}
val failed = Maybe.fx { parse("1").bind() + parse("x").bind() }

check(sum == Maybe.Just(3))
check(failed == Maybe.None<Int>())
```

Both functions live in `com.github.kotlinz.kotlinz.syntax`:

<!-- nocheck -->
```kotlin
fun <T, A> Monad<T>.fx(block: suspend MonadScope<T>.() -> A): K1<T, A>
fun <T, A> Monad<T>.fxReplay(block: suspend MonadScope<T>.() -> A): K1<T, A>
```

## Where it is available

| Companion helper | Implementation | Extra arguments |
|---|---|---|
| `Identity.fx` | `fx` | |
| `Eval.fx`, `Function0.fx` | Synchronous `runFx` | |
| `Maybe.fx` | Maybe-specific | |
| `Either.fx` | Either-specific | |
| `Try.fx` | Shared synchronous `runFx` with `TryFxScope` | |
| `IO.fx` | `IOFxScope` suspends at each bind and resumes in the `IO` interpreter | |
| `Reader.fx`, `State.fx`, `Function1.fx`, `IndexedState.fx` (state type unchanged) | Synchronous `runFx` | |
| `Gen.fx` | Synchronous `runFx` | |
| `Resource.fx` | Shared synchronous `runFx` with `ResourceFxScope` | |
| `Parser.fx` | Dedicated `ParserFx` runner | |
| `Writer.fx` | `fx` | `MonoidOf<W>` dictionary or monoid class |
| `Tuple2.fx` | `fx` | `MonoidOf<S>` dictionary or monoid class |
| `RWS.fx` | Synchronous `runFx` | `logMonoid: MonoidOf<W>` or `type: Class<W>` for a log type implementing `Monoid` |
| `Ior.fx` | Ior-specific | `SemigroupOf` dictionary or semigroup class |
| `MaybeT.fx` | `maybeTFx` | inner monad |
| `EitherT.fx` | `transformerFx` | inner monad |
| `ReaderT.fx`, `StateT.fx`, `IdentityT.fx`, `ContT.fx` | `fx` | inner monad |
| `MaybeT.fxReplay`, `EitherT.fxReplay`, `ReaderT.fxReplay`, `StateT.fxReplay`, `IdentityT.fxReplay` | `fxReplay` | inner monad |
| `WriterT.fx` | `fx` | inner monad followed by a `MonoidOf<W>` dictionary or monoid class |
| `RWST.fx`, `AccumT.fx` | `fx` | inner monad followed by `logMonoid: MonoidOf<W>` or `type: Class<W>` for a log type implementing `Monoid` |
| `IorT.fx` (both overloads) | `iorTFx` | inner monad and `SemigroupOf` dictionary or semigroup class |
| `WriterT.fxReplay`, `RWST.fxReplay`, `AccumT.fxReplay` | `fxReplay` | inner monad and a `MonoidOf<W>` dictionary or monoid class |
| `IorT.fxReplay` | `fxReplay` | inner monad and `SemigroupOf` dictionary or semigroup class |
| `ListK.fx` | Iterative depth-first replay | |
| `NonEmptyList.fx`, `LazyList.fx`, `Chain.fx`, `Tree.fx`, `Free.fx`, `Freer.fx`, `Select.fx`, `Logic.fx` | `fxReplay` | |
| `ListT.fx`, `LogicT.fx`, `SelectT.fx` | `fxReplay` | inner monad |
| `FreeT.fx` | `fxReplay` | functor and inner monad |

`Maybe.fx` and `Either.fx` unwind active `finally` blocks when a bind encounters `None` or `Left`,
respectively. Broad catch clauses around a bind can intercept the internal signal. If the block returns
normally after catching it, the result is still `None` or the first `Left`.

`Ior.fx` also unwinds active `finally` blocks on the first `Left`. It combines the left values from
preceding `Both` binds in bind order, followed by the terminating `Left` value.

`Try.fx` runs the block immediately inside `Try.of`. An uncaught `Exception` becomes a `Failure`, while
an `Error` thrown by the block propagates. Binding an existing `Try.Failure` preserves its cause even
when that cause is an `Error`.

On the first failed bind, `TryFxScope` records the cause and throws an internal `Throwable` to unwind
the block. A surrounding `finally` runs. If a `catch (e: Throwable)` intercepts the signal and returns
a value, or another bind fails in `catch` or `finally`, `Try.fx` still returns the first `Failure`.

The generic `Monad.fx` extension suspends at `.bind()` and resumes through the monad's success
callback. With a `TryMonad` instance, a failed bind skips that callback, leaving the block suspended and its
surrounding `finally` unexecuted.

`Parser.fx` uses the dedicated `ParserFx` runner. Each `.bind()` suspends the block and schedules the
next parser. The runner executes pending binds in a loop, resuming the block on success. This keeps
stack usage constant across long chains of sequential binds in a `Parser.fx` block.

Any other monad can use the extension directly on an instance, for example `Cont` or `Codensity`, which have no
companion helper:

```kotlin
import com.github.kotlinz.kotlinz.data.cont.Cont
import com.github.kotlinz.kotlinz.data.cont.ContMonad
import com.github.kotlinz.kotlinz.data.cont.eval
import com.github.kotlinz.kotlinz.syntax.fx

val viaInstance = Cont.narrow(object : ContMonad<Int> {}.fx { Cont.pure<Int, Int>(20).bind() + 1 })
check(viaInstance.eval() == 21)
```

Type arguments that cannot be inferred from the block (the error type of `Either`, the environment of `Reader`,
the state of `State`, ...) have to be given explicitly:

```kotlin
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.rws.RWS
import com.github.kotlinz.kotlinz.data.state.State

val either = Either.fx<String, Int> {
  val a = Either.Right<String, Int>(1).bind()
  val b = Either.Left<String, Int>("boom").bind()
  a + b
}
check(either == Either.Left<String, Int>("boom"))

val counter = State.fx<Int, Int> {
  val n = State.get<Int>().bind()
  State.put(n + 1).bind()
  n * 10
}
check(counter.run(1) == Pair(10, 2))

val type = ListMonoid::class.java
val rws = RWS.fx<Int, ListMonoid, Int, Int>(type) {
  val r = RWS.ask<Int, ListMonoid, Int>(type).bind()
  val s = RWS.get<Int, ListMonoid, Int>(type).bind()
  RWS.tell<Int, ListMonoid, Int>(type, ListMonoid(listOf("r=$r s=$s"))).bind()
  RWS.put<Int, ListMonoid, Int>(type, r + s).bind()
  r * s
}
check(rws.run(2, 5) == Triple(10, 7, ListMonoid(listOf("r=2 s=5"))))
```

Both `RWS.fx` and `RWST.fx` support plain log values such as `List<String>` through a
`MonoidOf<W>` dictionary. See the [ordered list log example](transformers.md#rwst).

## Short-circuiting transformer binds

`MaybeT.fx`, `EitherT.fx` and both overloads of `IorT.fx` share the `FxCoroutine` runner. When the
base monad delivers a transformer-level `None` (`MaybeT`) or `Left` (`EitherT` or `IorT`), `.bind()`
short-circuits the block. Active `finally` blocks run from the innermost to the outermost.

`IorT.fx` combines warnings from `Both` binds in order, including those in `finally` on success.
On failure, the result combines the preceding warnings with the first `Left`. A `Both` bound in
`finally` after that failure still runs its base effect and yields its right value, but its warning
is discarded. A later `Left` also leaves the original failure intact.

```kotlin
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybet.MaybeT

val identity = object : IdentityMonad {}
var cleaned = false
val result = MaybeT.fx(identity) {
  try {
    MaybeT.none<Identity.T, Int>(identity).bind()
  } finally {
    cleaned = true
  }
}
check(result.run == Identity(Maybe.None<Int>()))
check(cleaned)
```

Generic `Monad.fx` on a transformer instance resumes only through the transformer's success callback.
A transformer-level `None` or `Left` skips that callback, leaving the block suspended. Even with the
companion helpers, if the **base monad** skips its own callback, the block stays suspended and its
`finally` blocks do not run.

These helpers require a single-shot base monad that calls its callback at most once per bind.
With a lazy base such as `IO`, each `unsafeRun()` starts the block afresh. Cleanup runs when that
run reaches the short-circuit, not when the comprehension is built.

## Lazy monads

The lazy companion helpers marked synchronous `runFx` evaluate each bound computation directly at its
`.bind()` call when the enclosing computation runs. An exception from that evaluation is thrown at
the call, so a surrounding `catch` can recover and `finally` runs whether the exception is caught or
propagates.

`Gen.fx` defers its block until the resulting generator runs. Each call to `sample(seed)` or
`run(seed)` starts the block from the beginning with a fresh `GenFxScope`. The scope evaluates
each bound generator synchronously, so its exception is thrown at the `.bind()` call. A local
`try`/`catch` around that call can recover and let the sample complete.

`State.fx` and `Reader.fx` defer the block until the computation runs. Each run starts a fresh coroutine.

Each `unsafeRun()` starts a fresh coroutine for the `IO.fx` block. The interpreter runs synchronously,
but each `.bind()` suspends the block while the interpreter evaluates the bound `IO`. When the block
resumes, `.bind()` returns the value or throws the original failure.

Use `inner.bind()` inside `IO.fx` to keep deeply nested effects in the same stack-safe interpreter loop.
Calling `inner.unsafeRun()` starts another loop on the JVM call stack.

```kotlin
import com.github.kotlinz.kotlinz.data.io.IO

var count = 0
val io = IO.fx { IO { count += 1; count }.bind() * 10 }
val before = count

check(before == 0)
check(io.unsafeRun() == 10)
check(io.unsafeRun() == 20)
```

If a bound `IO` throws, the exception is raised at the `.bind()` call. A surrounding `catch` can recover,
and `finally` runs as usual. An uncaught exception propagates to the caller of `unsafeRun()`.

```kotlin
import com.github.kotlinz.kotlinz.data.io.IO

val recovered = IO.fx {
  try {
    IO.raiseError<Int>(IllegalStateException("boom")).bind()
  } catch (_: IllegalStateException) {
    42
  }
}
check(recovered.unsafeRun() == 42)
```

`Resource.fx` defers the block until the resulting resource is acquired, for example when the `IO`
from `use` or `allocate` runs. The shared synchronous runner executes the block, and
`ResourceFxScope` acquires each bound resource synchronously at its `.bind()` call, using the
current release stack. If acquisition throws, the exception surfaces at that call.
A local `catch` around the bind can return a recovery value,
and the enclosing `finally` runs as usual, even if the exception escapes the block.

`Eval.fx` defers the block until the first read of `value`. If the block throws, the exception propagates
to the caller and the next read starts a fresh coroutine from the beginning of the block. Once a read
succeeds, later reads of that same `Eval` return the cached result without running the block again.

```kotlin
import com.github.kotlinz.kotlinz.data.eval.Eval

var runs = 0
val result = Eval.fx { ++runs }

check(runs == 0)
check(result.value == 1)
check(result.value == 1)
check(runs == 1)
```

## Multi-shot monads: `fxReplay`

A Kotlin coroutine continuation can be resumed only once, so the generic `Monad.fx` extension is correct
only for monads whose `bind` calls the continuation **at most once** per run. `ListK`, `NonEmptyList`,
`LazyList`, `Chain` and `Tree` call it once per element, `Select` / `SelectT` and the backtracking
`ListT` / `LogicT` call it several times, and `Free`, `Freer` and `FreeT` may be interpreted into such a monad.
For these, `fxReplay` re-runs the block from the start for every bound value, replaying previously bound values
from a history:

```kotlin
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf

val pairs = ListK.fx {
  val a = listKOf(1, 2).bind()
  val b = listKOf("x", "y").bind()
  "$a$b"
}
check(pairs == listKOf("1x", "1y", "2x", "2y"))
```

Replay can repeat code before and between binds. Keep the block deterministic so each replay reaches the
same binds for the same history. Express effects through the monad, since external effects such as the
counter update below can run multiple times:

```kotlin
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf

var executions = 0
val result = ListK.fx {
  executions += 1
  val a = listKOf(1, 2, 3).bind()
  a * 2
}

check(result == listKOf(2, 4, 6))
check(executions == 4)
```

Use the companion `fxReplay` helpers listed above when the inner monad can produce multiple branches.
For example, replay preserves both the values and their states in this `StateT` comprehension:

```kotlin
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.statet.StateT

val list = object : ListKMonad {}
val program = StateT.fxReplay(list) {
  val a = StateT(list) { s: Int -> listKOf(Pair(1, s + 1), Pair(2, s + 2)) }.bind()
  a * 10
}
check(program.run(0) == listKOf(Pair(10, 1), Pair(20, 2)))
```

For other transformers that need replay and lack a replay-based helper, call the `fxReplay` extension on
the transformer's monad instance.

## Caveats

- **Pick the right variant.** Calling generic `Monad.fx` on a multi-shot monad (for example
  `object : ListKMonad {}.fx { ... }`) does not produce a meaningful result and can fail at runtime with a
  `ClassCastException`. Each companion helper uses the implementation listed above. For `MaybeT`, `EitherT`, `ReaderT`,
  `StateT`, `IdentityT`, `WriterT`, `RWST`, `AccumT`, and `IorT`, use `fx` only when the inner monad calls its
  callback at most once per bind. Use `fxReplay` with a branching inner monad such as `ListK`.
- **Replay cost depends on branching.** When each of `n` binds yields one value, `fxReplay` revisits
  `1 + 2 + … + n` previously bound values in total, so replay work is quadratic. When each bind yields
  two choices, `ListK.fx` produces `2^n` results. The `pairs` example above starts the block seven times
  (once initially, twice after choosing `a`, and four times after choosing `b`).
  `ListK.fx` uses an explicit stack to avoid growing the JVM call stack per bind.
- **The generic `Monad.fx` extension can overflow the stack in long blocks.** Each `.bind()` nests the rest of the block
  inside the monad's `bind`, so repeated binds (for example `repeat(100_000) { m.bind() }`) can throw
  `StackOverflowError` even for `Identity`. Use `MonadRec.tailRecM` or `Free` interpreted into a `MonadRec` for long loops (see
  [MonadRec](type-classes/functor-applicative-monad.md#monadrec)).
- **Restricted suspension.** `MonadScope` is annotated with `@RestrictsSuspension`, so only `.bind()` can be called
  inside the block; other suspending functions (`delay`, `withContext`, ...) are not allowed. `fx` is not an
  integration with `kotlinx.coroutines`.
- **Exceptions** thrown inside the block propagate like in ordinary code, except where the monad itself catches
  them (`Try.fx` turns them into `Failure`).
