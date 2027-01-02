package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Applicative instance for [Const] backed by a [Monoid] class. */
interface ConstApplicative<S: Monoid<*, S>>: Applicative<K1<Const.T, S>>, ConstFunctor<S> {
  companion object {
    /** Builds a [Const] applicative that accumulates values using [monoid]. */
    fun <S> from(monoid: MonoidOf<S>): Applicative<K1<Const.T, S>> =
      ConstInstance(monoid)
  }

  /** Class of the monoid used to combine values. */
  val type: Class<S>

  override fun <A> pure(v: A): Const<S, A> = constPure(Monoid.mzero(type))

  override fun <A, B> ap(f: K1<K1<Const.T, S>, (A) -> B>, v: K1<K1<Const.T, S>, A>): Const<S, B> {
    val monoidType = type
    return constAp(f, v) { a, b -> Monoid.op(monoidType, a, b) }
  }
}

internal class ConstInstance<S>(val monoid: MonoidOf<S>) : Applicative<K1<Const.T, S>>, ConstFunctor<S> {
  override fun <A> pure(v: A): Const<S, A> = constPure(monoid.empty)

  override fun <A, B> ap(f: K1<K1<Const.T, S>, (A) -> B>, v: K1<K1<Const.T, S>, A>): Const<S, B> =
    constAp(f, v, monoid.combine)
}

private fun <S, A> constPure(empty: S): Const<S, A> = Const(empty)

private fun <S, A, B> constAp(
  f: K1<K1<Const.T, S>, (A) -> B>,
  v: K1<K1<Const.T, S>, A>,
  combine: (S, S) -> S,
): Const<S, B> = Const(combine(Const.narrow(f).value, Const.narrow(v).value))
