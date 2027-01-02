package com.github.kotlinz.kotlinz.data.tracedt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.ComonadTrans

/** Class-backed TracedTComonadTrans instance. */
interface TracedTComonadTrans<M : Monoid<*, M>, W> : TracedTComonadTransWithMonoid<M, W>, TracedTComonad<M, W>

/** ComonadTrans instance for [TracedT]. */
interface TracedTComonadTransWithMonoid<M, W> : ComonadTrans<W, K2<TracedT.T, M, W>>, TracedTComonadWithMonoid<M, W> {
    override fun <A> lower(v: K1<K2<TracedT.T, M, W>, A>): K1<W, A> =
        comonad.fmap({ g -> g(offsetMonoid.empty) }, TracedT.narrow(v).run)
}
