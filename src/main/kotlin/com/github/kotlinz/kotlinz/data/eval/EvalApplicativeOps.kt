package com.github.kotlinz.kotlinz.data.eval

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative lifting helpers for [Eval]. */
interface EvalApplicativeOps: ApplicativeOps<Eval.T>, EvalMonad {
  override fun <A, B> liftA(f: (A) -> B): (K1<Eval.T, A>) -> Eval<B> {
    val lifted = super.liftA(f)
    return { a -> Eval.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<Eval.T, A>, K1<Eval.T, B>) -> Eval<C> {
    val lifted = super.liftA2(f)
    return { a, b -> Eval.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<Eval.T, A>, K1<Eval.T, B>, K1<Eval.T, C>) -> Eval<D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Eval.narrow(lifted(a, b, c)) }
  }
}
