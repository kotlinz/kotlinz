package com.github.kotlinz.kotlinz.data.function

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Derived applicative helpers (liftA..liftA3) for [Function0]. */
interface Function0ApplicativeOps: ApplicativeOps<Function0.T>, Function0Monad {
  override fun <A, B> liftA(f: (A) -> B): (K1<Function0.T, A>) -> Function0<B> {
    val lifted = super.liftA(f)
    return { a -> Function0.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<Function0.T, A>, K1<Function0.T, B>) -> Function0<C> {
    val lifted = super.liftA2(f)
    return { a, b -> Function0.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<Function0.T, A>, K1<Function0.T, B>, K1<Function0.T, C>) -> Function0<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Function0.narrow(lifted(a, b, c)) }
  }
}
