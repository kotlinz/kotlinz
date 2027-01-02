package com.github.kotlinz.kotlinz.data.tracedt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.Functor
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Comonad

/** Class-backed TracedTFunctor instance. */
interface TracedTFunctor<M : Monoid<*, M>, W> : TracedTFunctorWithMonoid<M, W> {
    val type: Class<M>
    override val offsetMonoid: MonoidOf<M> get() = MonoidOf.fromClass(type)
}

/** Functor instance for [TracedT]. */
interface TracedTFunctorWithMonoid<M, W> : Functor<K2<TracedT.T, M, W>> {
    val offsetMonoid: MonoidOf<M>
    /** The base comonad. */
    val comonad: Comonad<W>

    override fun <A, B> fmap(f: (A) -> B, v: K1<K2<TracedT.T, M, W>, A>): TracedT<M, W, B> {
        val tracedT = TracedT.narrow(v)
        return TracedT(comonad, tracedT.offsetMonoid, comonad.fmap({ g: (M) -> A -> { m: M -> f(g(m)) } }, tracedT.run))
    }
}
