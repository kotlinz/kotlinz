package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** ApplicativeOps (liftA family) for [NonEmptyList]. */
interface NonEmptyListApplicativeOps: ApplicativeOps<NonEmptyList.T>, NonEmptyListApplicative {
  override fun <A, B> liftA(f: (A) -> B): (K1<NonEmptyList.T, A>) -> NonEmptyList<B> {
    val lifted = super.liftA(f)
    return { a -> NonEmptyList.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<NonEmptyList.T, A>, K1<NonEmptyList.T, B>) -> NonEmptyList<C> {
    val lifted = super.liftA2(f)
    return { a, b -> NonEmptyList.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<NonEmptyList.T, A>, K1<NonEmptyList.T, B>, K1<NonEmptyList.T, C>) -> NonEmptyList<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> NonEmptyList.narrow(lifted(a, b, c)) }
  }
}
