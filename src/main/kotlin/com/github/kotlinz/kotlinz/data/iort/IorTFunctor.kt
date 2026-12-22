package com.github.kotlinz.kotlinz.data.iort

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.Functor
import com.github.kotlinz.kotlinz.type.group.Semigroup
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Functor instance for [IorT]; requires the underlying [monad] and the Semigroup class [type] of the left side. */
interface IorTFunctor<F, A: Semigroup<*, A>> : IorTFunctorOf<F, A> {
    override val type: Class<A>
    override val semigroup: SemigroupOf<A> get() = SemigroupOf.from(type)
}

/** Dictionary-backed Functor for [IorT]. */
interface IorTFunctorOf<F, A> : Functor<K2<IorT.T, F, A>> {
    /** The [Monad] instance for the underlying effect. */
    val monad: Monad<F>
    val semigroup: SemigroupOf<A>
    /** The original class, when constructed from a class-based instance. */
    val type: Class<A>? get() = null

    override fun <B, C> fmap(f: (B) -> C, v: K1<K2<IorT.T, F, A>, B>): IorT<F, A, C> {
        val source = IorT.narrow(v)
        val run = monad.fmap({ ior: Ior<A, B> -> ior fmap f }, source.run)
        return IorT(monad, source.semigroup, source.sourceType, run)
    }
}
