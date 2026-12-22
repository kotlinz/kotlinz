package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K4
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

/** MonadWriter instance for [RWST]. */
interface RWSTMonadWriter<F, R, W, S> : MonadWriter<K4<RWST.T, F, R, W, S>, W>, RWSTMonad<F, R, W, S> {
    override fun <A> writer(v: Pair<A, W>): RWST<F, R, W, S, A> = RWST(monad, logMonoid) { _, s -> monad.pure(Triple(v.first, s, v.second)) }

    override fun <A> listen(v: K1<K4<RWST.T, F, R, W, S>, A>): RWST<F, R, W, S, Pair<A, W>> =
        RWST.narrow(v).mapResult { (a, s, w) -> Triple(Pair(a, w), s, w) }

    override fun <A> pass(v: K1<K4<RWST.T, F, R, W, S>, Pair<A, (W) -> W>>): RWST<F, R, W, S, A> =
        RWST.narrow(v).mapResult { (pair, s, w) -> Triple(pair.first, s, pair.second(w)) }

    override fun tell(w: W): RWST<F, R, W, S, Unit> = writer(Pair(Unit, w))

    @Deprecated("Retains the JVM signature for callers compiled against the bounded log type.", level = DeprecationLevel.HIDDEN)
    @Suppress("UNCHECKED_CAST")
    fun tell(w: Monoid<*, *>): RWST<F, R, W, S, Unit> = tell(w as W)
}
