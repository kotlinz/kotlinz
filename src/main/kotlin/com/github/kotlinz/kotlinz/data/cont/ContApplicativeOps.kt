package com.github.kotlinz.kotlinz.data.cont

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** ApplicativeOps instance for [Cont]. */
interface ContApplicativeOps<R>: ApplicativeOps<K1<Cont.T, R>>, ContMonad<R> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Cont.T, R>, A>) -> Cont<R, B> {
    val lifted = super.liftA(f)
    return { a -> Cont.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Cont.T, R>, A>, K1<K1<Cont.T, R>, B>) -> Cont<R, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Cont.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Cont.T, R>, A>, K1<K1<Cont.T, R>, B>, K1<K1<Cont.T, R>, C>) -> Cont<R, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Cont.narrow(lifted(a, b, c)) }
  }
}
