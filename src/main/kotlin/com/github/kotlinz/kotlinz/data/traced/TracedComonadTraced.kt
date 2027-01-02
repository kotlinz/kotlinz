package com.github.kotlinz.kotlinz.data.traced

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.ComonadTraced

/** Class-backed TracedComonadTraced instance. */
interface TracedComonadTraced<M: Monoid<*, M>> : TracedComonadTracedWithMonoid<M>, TracedComonad<M>

/** ComonadTraced instance for [Traced]. */
interface TracedComonadTracedWithMonoid<M> : ComonadTraced<K1<Traced.T, M>, M>, TracedComonadWithMonoid<M> {
  override fun <A> trace(m: M, v: K1<K1<Traced.T, M>, A>): A = Traced.narrow(v).run(m)
}
