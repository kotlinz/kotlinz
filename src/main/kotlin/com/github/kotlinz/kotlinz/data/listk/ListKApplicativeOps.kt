package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative lifting helpers for [ListK]. */
interface ListKApplicativeOps: ApplicativeOps<ListK.T>, ListKApplicative {
  override fun <A, B> liftA(f: (A) -> B): (K1<ListK.T, A>) -> ListK<B> {
    val lifted = super.liftA(f)
    return { a -> ListK.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<ListK.T, A>, K1<ListK.T, B>) -> ListK<C> {
    val lifted = super.liftA2(f)
    return { a, b -> ListK.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<ListK.T, A>, K1<ListK.T, B>, K1<ListK.T, C>) -> ListK<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> ListK.narrow(lifted(a, b, c)) }
  }
}
