package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Class-backed RWSMonad instance. */
interface RWSMonad<R, W: Monoid<*, W>, S> : RWSMonadWithMonoid<R, W, S>, RWSApplicative<R, W, S>

/** Monad instance for [RWS]; logs are combined with the supplied log monoid. */
interface RWSMonadWithMonoid<R, W, S>: Monad<K3<RWS.T, R, W, S>>, RWSApplicativeWithMonoid<R, W, S> {
  override fun <A> join(v: K1<K3<RWS.T, R, W, S>, K1<K3<RWS.T, R, W, S>, A>>): RWS<R, W, S, A> =
    bind({ it }, v)

  override fun <A, B> bind(f: (A) -> K1<K3<RWS.T, R, W, S>, B>, v: K1<K3<RWS.T, R, W, S>, A>): RWS<R, W, S, B> =
    chain(RWS.narrow(v), { a -> RWS.narrow(f(a)) }) { _, b -> b }
}
