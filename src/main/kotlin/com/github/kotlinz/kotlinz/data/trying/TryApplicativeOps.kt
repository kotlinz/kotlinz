package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative lifting helpers for [Try]. */
interface TryApplicativeOps: ApplicativeOps<Try.T>, TryApplicative {
  override fun <A, B> liftA(f: (A) -> B): (K1<Try.T, A>) -> Try<B> {
    val lifted = super.liftA(f)
    return { a -> Try.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<Try.T, A>, K1<Try.T, B>) -> Try<C> {
    val lifted = super.liftA2(f)
    return { a, b -> Try.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<Try.T, A>, K1<Try.T, B>, K1<Try.T, C>) -> Try<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Try.narrow(lifted(a, b, c)) }
  }
}
