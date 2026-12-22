package com.github.kotlinz.kotlinz.data.iort

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.group.Semigroup
import com.github.kotlinz.kotlinz.type.monad.MFunctor
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/** Class-backed entry point retained for existing [IorT] callers. */
interface IorTMFunctor<F, G, A: Semigroup<*, A>> : IorTMFunctorOf<F, G, A> {
    /** The legacy class token. Hoisting preserves the source transformer's own metadata. */
    val type: Class<A>
}

/** Moves [IorT] from base `F` to base `G`, preserving its semigroup for any warning type. */
interface IorTMFunctorOf<F, G, A> : MFunctor<F, G, K2<IorT.T, F, A>, K2<IorT.T, G, A>> {
    /** The monad of the target base `G`. */
    val target: Monad<G>

    override fun <B> hoist(nt: NaturalTransformation<F, G>, v: K1<K2<IorT.T, F, A>, B>): IorT<G, A, B> {
        return IorT.narrow(v).hoist(target, nt)
    }
}
