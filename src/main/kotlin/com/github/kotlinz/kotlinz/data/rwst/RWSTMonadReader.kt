package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K4
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadReader

/** Class-backed RWSTMonadReader instance. */
interface RWSTMonadReader<F, R, W: Monoid<*, W>, S> : RWSTMonadReaderWithMonoid<F, R, W, S>, RWSTMonad<F, R, W, S>

/** MonadReader instance for [RWST]. */
interface RWSTMonadReaderWithMonoid<F, R, W, S> : MonadReader<K4<RWST.T, F, R, W, S>, R>, RWSTMonadWithMonoid<F, R, W, S> {
    override fun ask(): RWST<F, R, W, S, R> = RWST(monad, logMonoid) { r, s -> monad.pure(Triple(r, s, logMonoid.empty)) }

    override fun <A> local(f: (R) -> R, v: K1<K4<RWST.T, F, R, W, S>, A>): RWST<F, R, W, S, A> {
        val rwst = RWST.narrow(v)
        return RWST(monad, logMonoid) { r, s -> rwst.run(f(r), s) }
    }
}
