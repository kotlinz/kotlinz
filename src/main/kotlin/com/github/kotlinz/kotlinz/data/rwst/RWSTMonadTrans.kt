package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K4
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadTrans

/** Class-backed RWSTMonadTrans instance. */
interface RWSTMonadTrans<F, R, W: Monoid<*, W>, S> : RWSTMonadTransWithMonoid<F, R, W, S>, RWSTMonad<F, R, W, S>

/** MonadTrans instance for [RWST]: lifted computations keep the state and log nothing. */
interface RWSTMonadTransWithMonoid<F, R, W, S> : MonadTrans<F, K4<RWST.T, F, R, W, S>>, RWSTMonadWithMonoid<F, R, W, S> {
    override fun <A> lift(v: K1<F, A>): RWST<F, R, W, S, A> {
        return RWST(monad, logMonoid) { _, s -> monad.fmap({ a -> Triple(a, s, logMonoid.empty) }, v) }
    }
}
