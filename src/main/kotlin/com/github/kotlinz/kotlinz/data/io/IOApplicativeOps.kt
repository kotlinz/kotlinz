package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Derived applicative helpers (liftA..liftA3) for [IO]. */
interface IOApplicativeOps: ApplicativeOps<IO.T>, IOMonad {
  override fun <A, B> liftA(f: (A) -> B): (K1<IO.T, A>) -> IO<B> {
    val lifted = super.liftA(f)
    return { a -> IO.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<IO.T, A>, K1<IO.T, B>) -> IO<C> {
    val lifted = super.liftA2(f)
    return { a, b -> IO.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<IO.T, A>, K1<IO.T, B>, K1<IO.T, C>) -> IO<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> IO.narrow(lifted(a, b, c)) }
  }
}
