package com.github.kotlinz.kotlinz.data.traced

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf

/**
 * The traced (cowriter) comonad: a function `M -> A` from an accumulated monoidal value `M`.
 *
 * Use it for computations that look "ahead" by appending to a monoidal position, e.g. querying a
 * value relative to the current offset. Has Functor, Copointed and Comonad instances; all use
 * the supplied offset monoid.
 *
 * ```kotlin
 * val offsets = MonoidOf("") { a, b -> a + b }
 * val traced = Traced(offsets) { m: String -> m.length }
 * traced.extract()    // 0
 * traced.trace("abc") // 3
 * ```
 *
 * @property offsetMonoid supplies the identity and combines outer and inner offsets.
 * @property run the traced function.
 */
class Traced<M, A>(val offsetMonoid: MonoidOf<M>, val run: (M) -> A): K2<Traced.T, M, A> {
  constructor(type: Class<M>, run: (M) -> A): this(MonoidOf.fromLegacyClass(type, "offset"), run)

  class T

  /** The offset class for class-backed computations. Throws for dictionary-backed computations. */
  val type: Class<M> get() = checkNotNull(offsetMonoid.sourceClass) { "This computation uses a monoid dictionary" }

  companion object {
    /** Downcasts a higher-kinded value to its concrete type. */
    fun <M, A> narrow(v: K1<K1<T, M>, A>): Traced<M, A> = v as Traced<M, A>
  }

  /** Runs the function at the accumulated value `m`. */
  fun trace(m: M): A = run(m)
  /** Runs the function at a value derived from the current focus. */
  fun traces(f: (A) -> M): A = run(f(extract()))
  /** Pairs each result with the accumulated value it was computed at. */
  fun listen(): Traced<M, Pair<A, M>> = Traced(offsetMonoid) { m -> Pair(run(m), m) }
  /** Transforms the accumulated value before running the function. */
  fun censor(f: (M) -> M): Traced<M, A> = Traced(offsetMonoid) { m -> run(f(m)) }

  // Comonad
  /** Maps the result of the function. */
  infix fun <B> fmap(f: (A) -> B): Traced<M, B> = comonad.fmap(f, this)
  /** Runs the function at `mzero`. */
  fun extract(): A = comonad.extract(this)
  /** Returns a nested Traced whose inner trace is appended to the outer one. */
  fun duplicate(): Traced<M, K1<K1<T, M>, A>> = comonad.duplicate(this)
  /** Computes a new Traced by applying `f` to the Traced shifted by every accumulated value. */
  infix fun <B> extend(f: (K1<K1<T, M>, A>) -> B): Traced<M, B> = comonad.extend(f, this)
  private val comonad = TracedInstance(offsetMonoid)
}
