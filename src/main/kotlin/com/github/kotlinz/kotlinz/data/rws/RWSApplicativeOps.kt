package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Class-backed RWSApplicativeOps instance. */
interface RWSApplicativeOps<R, W: Monoid<*, W>, S> : RWSApplicativeOpsWithMonoid<R, W, S>, RWSMonad<R, W, S>

/** ApplicativeOps (liftA family) for [RWS]. */
interface RWSApplicativeOpsWithMonoid<R, W, S>: ApplicativeOps<K3<RWS.T, R, W, S>>, RWSMonadWithMonoid<R, W, S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K3<RWS.T, R, W, S>, A>) -> RWS<R, W, S, B> {
    val lifted = super.liftA(f)
    return { a -> RWS.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K3<RWS.T, R, W, S>, A>, K1<K3<RWS.T, R, W, S>, B>) -> RWS<R, W, S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> RWS.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K3<RWS.T, R, W, S>, A>, K1<K3<RWS.T, R, W, S>, B>, K1<K3<RWS.T, R, W, S>, C>) -> RWS<R, W, S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> RWS.narrow(lifted(a, b, c)) }
  }
}
