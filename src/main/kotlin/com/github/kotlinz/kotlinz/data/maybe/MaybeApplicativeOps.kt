package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative lifting helpers for [Maybe]. */
interface MaybeApplicativeOps: ApplicativeOps<Maybe.T>, MaybeApplicative {
  override fun <A, B> liftA(f: (A) -> B): (K1<Maybe.T, A>) -> Maybe<B> {
    val lifted = super.liftA(f)
    return { a -> Maybe.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<Maybe.T, A>, K1<Maybe.T, B>) -> Maybe<C> {
    val lifted = super.liftA2(f)
    return { a, b -> Maybe.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<Maybe.T, A>, K1<Maybe.T, B>, K1<Maybe.T, C>) -> Maybe<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Maybe.narrow(lifted(a, b, c)) }
  }
}
