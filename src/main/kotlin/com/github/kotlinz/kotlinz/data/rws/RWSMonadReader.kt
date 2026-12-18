package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadReader

/** Class-backed RWSMonadReader instance. */
interface RWSMonadReader<R, W: Monoid<*, W>, S> : RWSMonadReaderWithMonoid<R, W, S>, RWSMonad<R, W, S>

/** MonadReader instance for [RWS]. */
interface RWSMonadReaderWithMonoid<R, W, S>: MonadReader<K3<RWS.T, R, W, S>, R>, RWSMonadWithMonoid<R, W, S> {
  override fun ask(): RWS<R, W, S, R> = RWS(logMonoid) { r, s -> Triple(r, s, logMonoid.empty) }

  override fun <A> local(f: (R) -> R, v: K1<K3<RWS.T, R, W, S>, A>): RWS<R, W, S, A> {
    val rws = RWS.narrow(v)
    return RWS(logMonoid) { r, s -> rws.run(f(r), s) }
  }
}
