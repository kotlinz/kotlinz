package com.github.kotlinz.kotlinz.data.accumt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.Functor
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Class-backed AccumTFunctor instance. */
interface AccumTFunctor<F, W: Monoid<*, W>> : AccumTFunctorWithMonoid<F, W> {
    val type: Class<W>
    override val logMonoid: MonoidOf<W> get() = MonoidOf.fromClass(type)
}

/** Functor instance for [AccumT]; maps results using [monad] and keeps the source output dictionary. */
interface AccumTFunctorWithMonoid<F, W> : Functor<K2<AccumT.T, F, W>> {
    /** The underlying monad. */
    val monad: Monad<F>
    /** Supplies the identity and combination operation for the accumulated output. */
    val logMonoid: MonoidOf<W>

    override fun <A, B> fmap(f: (A) -> B, v: K1<K2<AccumT.T, F, W>, A>): AccumT<F, W, B> =
        AccumT.narrow(v).mapResult(monad, f)
}
