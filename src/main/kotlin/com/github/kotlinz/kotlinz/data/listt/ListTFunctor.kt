package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Functor
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadRec

/** Functor instance for [ListT]; requires a `Monad<F>` for the underlying effect. */
interface ListTFunctor<F> : Functor<K1<ListT.T, F>> {
    /** The underlying monad. */
    val monad: Monad<F>

    override fun <A, B> fmap(f: (A) -> B, v: K1<K1<ListT.T, F>, A>): ListT<F, B> {
        val base = monad
        val source = ListT.narrow(v)
        return if (base is MonadRec<F>) source.bindRec(base) { ListT.pure(base, f(it)) }
        else ListT(base) {
            base.fmap({ step: ListTStep<F, A> -> step fmap { (a, rest) -> Pair(f(a), fmap(f, rest)) } }, source.run)
        }
    }
}
