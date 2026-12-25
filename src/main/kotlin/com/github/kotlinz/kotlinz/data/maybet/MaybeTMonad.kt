package com.github.kotlinz.kotlinz.data.maybet

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Monad instance for [MaybeT]; requires a `Monad<F>` for the underlying effect. */
interface MaybeTMonad<F> : Monad<K1<MaybeT.T, F>>, MaybeTApplicative<F>, MaybeTFunctor<F> {
    override fun <A> join(v: K1<K1<MaybeT.T, F>, K1<K1<MaybeT.T, F>, A>>): MaybeT<F, A> = bind({ it }, v)

    override fun <A, B> bind(f: (A) -> K1<K1<MaybeT.T, F>, B>, v: K1<K1<MaybeT.T, F>, A>): MaybeT<F, B> {
        return chain(MaybeT.narrow(v)) { a -> MaybeT.narrow(f(a)) }
    }
}
