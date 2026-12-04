package com.github.kotlinz.kotlinz.data.identity

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Derived applicative helpers (liftA..liftA3) for [Identity]. */
interface IdentityApplicativeOps: ApplicativeOps<Identity.T>, IdentityMonad {
  override fun <A, B> liftA(f: (A) -> B): (K1<Identity.T, A>) -> Identity<B> {
    val lifted = super.liftA(f)
    return { a -> Identity.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<Identity.T, A>, K1<Identity.T, B>) -> Identity<C> {
    val lifted = super.liftA2(f)
    return { a, b -> Identity.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<Identity.T, A>, K1<Identity.T, B>, K1<Identity.T, C>) -> Identity<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Identity.narrow(lifted(a, b, c)) }
  }
}
