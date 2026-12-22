package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.K4
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx
import com.github.kotlinz.kotlinz.type.group.Monoid

/**
 * Reader-Writer-State monad: a function `(R, S) -> Triple<A, S, W>` that reads an environment `R`,
 * threads a state `S` and accumulates a log `W`.
 *
 * Use it when a computation needs all three effects at once. [logMonoid] supplies the identity and combines logs.
 * Has instances for Functor, Applicative, Monad, MonadReader, MonadWriter and MonadState.
 *
 * ```kotlin
 * val type = StringMonoid::class.java
 * val program = RWS.ask<Int, StringMonoid, Int>(type) bind { r ->
 *   RWS.tell<Int, StringMonoid, Int>(type, StringMonoid("r=$r;")) bind {
 *     RWS.modify<Int, StringMonoid, Int>(type) { it + r } bind { RWS.get<Int, StringMonoid, Int>(type) }
 *   }
 * }
 * program.run(2, 10) // Triple(12, 12, StringMonoid("r=2;"))
 * ```
 */
class RWS<R, W, S, A>(
  val logMonoid: MonoidOf<W>,
  val run: (R, S) -> Triple<A, S, W>
): K4<RWS.T, R, W, S, A> {
  constructor(type: Class<W>, run: (R, S) -> Triple<A, S, W>): this(MonoidOf.fromLegacyClass(type), run)

  /** The Monoid class for class-backed computations. Throws for dictionary-backed computations. */
  val type: Class<W> get() = checkNotNull(logMonoid.sourceClass) { "This computation uses a monoid dictionary" }

  /** Higher-kinded witness tag for [RWS]. */
  class T

  companion object {
    /** Downcasts a higher-kinded value back to [RWS]. */
    fun <R, W, S, A> narrow(v: K1<K3<T, R, W, S>, A>) = v as RWS<R, W, S, A>

    // Monad
    /** Returns [v] without reading, logging or changing state. */
    fun <R, W: Monoid<*, W>, S, A> pure(type: Class<W>, v: A): RWS<R, W, S, A> = pure<R, W, S, A>(MonoidOf.fromClass(type), v)
    fun <R, W, S, A> pure(logMonoid: MonoidOf<W>, v: A): RWS<R, W, S, A> = monad<R, W, S>(logMonoid).pure(v)
    /** Flattens a nested [RWS], threading state and combining logs. */
    fun <R, W: Monoid<*, W>, S, A> join(type: Class<W>, v: K1<K3<T, R, W, S>, K1<K3<T, R, W, S>, A>>): RWS<R, W, S, A> = join<R, W, S, A>(MonoidOf.fromClass(type), v)
    fun <R, W, S, A> join(logMonoid: MonoidOf<W>, v: K1<K3<T, R, W, S>, K1<K3<T, R, W, S>, A>>): RWS<R, W, S, A> = monad<R, W, S>(logMonoid).join(v)
    private fun <R, W, S> monad(logMonoid: MonoidOf<W>) = object: RWSMonad<R, W, S> { override val logMonoid = logMonoid }
    /** Runs a monad comprehension in [RWS]. */
    fun <R, W: Monoid<*, W>, S, A> fx(type: Class<W>, block: suspend MonadScope<K3<T, R, W, S>>.() -> A): RWS<R, W, S, A> = fx<R, W, S, A>(MonoidOf.fromClass(type), block)
    fun <R, W, S, A> fx(logMonoid: MonoidOf<W>, block: suspend MonadScope<K3<T, R, W, S>>.() -> A): RWS<R, W, S, A> = RWS(logMonoid) { environment, initial ->
      val scope = RWSFxScope(logMonoid, environment, initial)
      Triple(scope.runFx(block), scope.state, scope.log)
    }

    // ApplicativeOps
    /** Lifts a unary function into [RWS] using the Applicative instance. */
    fun <R, W: Monoid<*, W>, S, A, B> liftA(type: Class<W>, f: (A) -> B) = liftA<R, W, S, A, B>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B> liftA(logMonoid: MonoidOf<W>, f: (A) -> B) = applicativeOps<R, W, S>(logMonoid).liftA(f)
    /** Lifts a binary function into [RWS] using the Applicative instance. */
    fun <R, W: Monoid<*, W>, S, A, B, C> liftA2(type: Class<W>, f: (A, B) -> C) = liftA2<R, W, S, A, B, C>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B, C> liftA2(logMonoid: MonoidOf<W>, f: (A, B) -> C) = applicativeOps<R, W, S>(logMonoid).liftA2(f)
    /** Lifts a ternary function into [RWS] using the Applicative instance. */
    fun <R, W: Monoid<*, W>, S, A, B, C, D> liftA3(type: Class<W>, f: (A, B, C) -> D) = liftA3<R, W, S, A, B, C, D>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B, C, D> liftA3(logMonoid: MonoidOf<W>, f: (A, B, C) -> D) = applicativeOps<R, W, S>(logMonoid).liftA3(f)
    private fun <R, W, S> applicativeOps(logMonoid: MonoidOf<W>) = object: RWSApplicativeOps<R, W, S> { override val logMonoid = logMonoid }

    // MonadOps
    /** Lifts a unary function into [RWS] using the Monad instance. */
    fun <R, W: Monoid<*, W>, S, A, B> liftM(type: Class<W>, f: (A) -> B) = liftM<R, W, S, A, B>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B> liftM(logMonoid: MonoidOf<W>, f: (A) -> B) = monadOps<R, W, S>(logMonoid).liftM(f)
    /** Lifts a binary function into [RWS] using the Monad instance. */
    fun <R, W: Monoid<*, W>, S, A, B, C> liftM2(type: Class<W>, f: (A, B) -> C) = liftM2<R, W, S, A, B, C>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B, C> liftM2(logMonoid: MonoidOf<W>, f: (A, B) -> C) = monadOps<R, W, S>(logMonoid).liftM2(f)
    /** Lifts a ternary function into [RWS] using the Monad instance. */
    fun <R, W: Monoid<*, W>, S, A, B, C, D> liftM3(type: Class<W>, f: (A, B, C) -> D) = liftM3<R, W, S, A, B, C, D>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A, B, C, D> liftM3(logMonoid: MonoidOf<W>, f: (A, B, C) -> D) = monadOps<R, W, S>(logMonoid).liftM3(f)
    private fun <R, W, S> monadOps(logMonoid: MonoidOf<W>) = object: RWSMonadOps<R, W, S> { override val logMonoid = logMonoid }

    // Primitives
    /** Returns the environment. */
    fun <R, W: Monoid<*, W>, S> ask(type: Class<W>): RWS<R, W, S, R> = ask<R, W, S>(MonoidOf.fromClass(type))
    fun <R, W, S> ask(logMonoid: MonoidOf<W>): RWS<R, W, S, R> = monadReader<R, W, S>(logMonoid).ask()
    /** Appends [w] to the log. */
    fun <R, W: Monoid<*, W>, S> tell(type: Class<W>, w: W): RWS<R, W, S, Unit> = tell<R, W, S>(MonoidOf.fromClass(type), w)
    fun <R, W, S> tell(logMonoid: MonoidOf<W>, w: W): RWS<R, W, S, Unit> = monadWriter<R, W, S>(logMonoid).tell(w)
    /** Returns the current state. */
    fun <R, W: Monoid<*, W>, S> get(type: Class<W>): RWS<R, W, S, S> = get<R, W, S>(MonoidOf.fromClass(type))
    fun <R, W, S> get(logMonoid: MonoidOf<W>): RWS<R, W, S, S> = monadState<R, W, S>(logMonoid).get()
    /** Replaces the state with [s]. */
    fun <R, W: Monoid<*, W>, S> put(type: Class<W>, s: S): RWS<R, W, S, Unit> = put<R, W, S>(MonoidOf.fromClass(type), s)
    fun <R, W, S> put(logMonoid: MonoidOf<W>, s: S): RWS<R, W, S, Unit> = monadState<R, W, S>(logMonoid).put(s)
    /** Updates the state with [f]. */
    fun <R, W: Monoid<*, W>, S> modify(type: Class<W>, f: (S) -> S): RWS<R, W, S, Unit> = modify<R, W, S>(MonoidOf.fromClass(type), f)
    fun <R, W, S> modify(logMonoid: MonoidOf<W>, f: (S) -> S): RWS<R, W, S, Unit> = monadState<R, W, S>(logMonoid).modify(f)

    // MonadWriter
    /** Returns the value of [v] and appends its log. */
    fun <R, W: Monoid<*, W>, S, A> writer(type: Class<W>, v: Pair<A, W>): RWS<R, W, S, A> = writer<R, W, S, A>(MonoidOf.fromClass(type), v)
    fun <R, W, S, A> writer(logMonoid: MonoidOf<W>, v: Pair<A, W>): RWS<R, W, S, A> = monadWriter<R, W, S>(logMonoid).writer(v)
    private fun <R, W, S> monadWriter(logMonoid: MonoidOf<W>) = object: RWSMonadWriter<R, W, S> { override val logMonoid = logMonoid }

    // MonadState
    /** Embeds a state transition function. */
    fun <R, W: Monoid<*, W>, S, A> state(type: Class<W>, f: (S) -> Pair<A, S>): RWS<R, W, S, A> = state<R, W, S, A>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A> state(logMonoid: MonoidOf<W>, f: (S) -> Pair<A, S>): RWS<R, W, S, A> = monadState<R, W, S>(logMonoid).state(f)
    private fun <R, W, S> monadState(logMonoid: MonoidOf<W>) = object: RWSMonadState<R, W, S> { override val logMonoid = logMonoid }

    // MonadReader
    /** Creates an [RWS] from a function of the environment. */
    fun <R, W: Monoid<*, W>, S, A> reader(type: Class<W>, f: (R) -> A): RWS<R, W, S, A> = reader<R, W, S, A>(MonoidOf.fromClass(type), f)
    fun <R, W, S, A> reader(logMonoid: MonoidOf<W>, f: (R) -> A): RWS<R, W, S, A> = narrow(monadReader<R, W, S>(logMonoid).reader(f))
    private fun <R, W, S> monadReader(logMonoid: MonoidOf<W>) = object: RWSMonadReader<R, W, S> { override val logMonoid = logMonoid }
  }

  // Monad
  /** Maps the result value with [f]. */
  infix fun <B> fmap(f: (A) -> B): RWS<R, W, S, B> = monad.fmap(f, this)
  /** Applies the function produced by [f] to the result value. */
  infix fun <B> ap(f: RWS<R, W, S, (A) -> B>): RWS<R, W, S, B> = monad.ap(f, this)
  /** Sequences this computation with one that depends on its result. */
  infix fun <B> bind(f: (A) -> RWS<R, W, S, B>): RWS<R, W, S, B> = monad.bind(f, this)
  private val monad = object: RWSMonad<R, W, S> { override val logMonoid = this@RWS.logMonoid }

  internal fun <B> mapResult(f: (Triple<A, S, W>) -> Triple<B, S, W>): RWS<R, W, S, B> =
    RWS(logMonoid) { r, s -> f(run(r, s)) }

  /** Runs this computation with an environment modified by [f]. */
  fun local(f: (R) -> R): RWS<R, W, S, A> = monadReader<R, W, S>(logMonoid).local(f, this)
  /** Runs the computation and returns the result value and the log. */
  fun eval(r: R, s: S): Pair<A, W> = run(r, s).let { Pair(it.first, it.third) }
  /** Runs the computation and returns the final state and the log. */
  fun exec(r: R, s: S): Pair<S, W> = run(r, s).let { Pair(it.second, it.third) }
}

private class RWSFxScope<R, W, S>(
  private val logMonoid: MonoidOf<W>,
  private val environment: R,
  initial: S,
) : MonadScope<K3<RWS.T, R, W, S>> {
  var state: S = initial
    private set
  var log: W = logMonoid.empty
    private set

  override suspend fun <A> K1<K3<RWS.T, R, W, S>, A>.bind(): A {
    val (value, nextState, nextLog) = RWS.narrow(this).run(environment, state)
    log = logMonoid.combine(log, nextLog)
    state = nextState
    return value
  }
}
