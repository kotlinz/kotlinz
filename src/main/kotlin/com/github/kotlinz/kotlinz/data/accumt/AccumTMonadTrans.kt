package com.github.kotlinz.kotlinz.data.accumt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadTrans

/** Class-backed AccumTMonadTrans instance. */
interface AccumTMonadTrans<F, W: Monoid<*, W>> : AccumTMonadTransWithMonoid<F, W>, AccumTMonad<F, W>

/** MonadTrans instance for [AccumT]: lifted computations add no output. */
interface AccumTMonadTransWithMonoid<F, W> : MonadTrans<F, K2<AccumT.T, F, W>>, AccumTMonadWithMonoid<F, W> {
    override fun <A> lift(v: K1<F, A>): AccumT<F, W, A> {
        return AccumT(monad, logMonoid) { _ -> monad.fmap({ a -> Pair(a, logMonoid.empty) }, v) }
    }
}
