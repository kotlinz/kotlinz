package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

/** Class-backed RWSMonadWriter instance. */
interface RWSMonadWriter<R, W: Monoid<*, W>, S> : RWSMonadWriterWithMonoid<R, W, S>, RWSMonad<R, W, S> {
  override fun tell(w: W): RWS<R, W, S, Unit> = super.tell(w)
}

/** MonadWriter instance for [RWS]. */
interface RWSMonadWriterWithMonoid<R, W, S>: MonadWriter<K3<RWS.T, R, W, S>, W>, RWSMonadWithMonoid<R, W, S> {
  override fun <A> writer(v: Pair<A, W>): RWS<R, W, S, A> = RWS(logMonoid) { _, s -> Triple(v.first, s, v.second) }

  override fun <A> listen(v: K1<K3<RWS.T, R, W, S>, A>): RWS<R, W, S, Pair<A, W>> =
    RWS.narrow(v).mapResult { (a, s, w) -> Triple(Pair(a, w), s, w) }

  override fun <A> pass(v: K1<K3<RWS.T, R, W, S>, Pair<A, (W) -> W>>): RWS<R, W, S, A> =
    RWS.narrow(v).mapResult { (pair, s, w) -> Triple(pair.first, s, pair.second(w)) }

  override fun tell(w: W): RWS<R, W, S, Unit> = writer(Pair(Unit, w))
}
