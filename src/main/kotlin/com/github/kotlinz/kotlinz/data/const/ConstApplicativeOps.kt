package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps
import com.github.kotlinz.kotlinz.type.group.Monoid

/** ApplicativeOps instance for [Const]. Requires A to be a Monoid. */
interface ConstApplicativeOps<S: Monoid<*, S>>: ApplicativeOps<K1<Const.T, S>>, ConstApplicative<S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Const.T, S>, A>) -> Const<S, B> {
    val lifted = super.liftA(f)
    return { a -> Const.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Const.T, S>, A>, K1<K1<Const.T, S>, B>) -> Const<S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Const.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Const.T, S>, A>, K1<K1<Const.T, S>, B>, K1<K1<Const.T, S>, C>) -> Const<S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Const.narrow(lifted(a, b, c)) }
  }
}
