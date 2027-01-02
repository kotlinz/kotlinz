package com.github.kotlinz.kotlinz.data.tracedt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Comonad

/** Class-backed TracedTComonad instance. */
interface TracedTComonad<M : Monoid<*, M>, W> : TracedTComonadWithMonoid<M, W>, TracedTFunctor<M, W>

/** Comonad instance for [TracedT]. */
interface TracedTComonadWithMonoid<M, W> : Comonad<K2<TracedT.T, M, W>>, TracedTFunctorWithMonoid<M, W> {
    override fun <A> extract(v: K1<K2<TracedT.T, M, W>, A>): A = TracedT.narrow(v).trace(offsetMonoid.empty)

    override fun <A> duplicate(v: K1<K2<TracedT.T, M, W>, A>): TracedT<M, W, K1<K2<TracedT.T, M, W>, A>> = extend({ it }, v)

    override fun <A, B> extend(f: (K1<K2<TracedT.T, M, W>, A>) -> B, v: K1<K2<TracedT.T, M, W>, A>): TracedT<M, W, B> {
        val offsets = offsetMonoid
        fun shift(w: K1<W, (M) -> A>, outer: M) = TracedT(comonad, offsets, comonad.fmap({ g ->
            { inner: M -> g(offsets.combine(outer, inner)) }
        }, w))
        return TracedT(comonad, offsets, comonad.extend({ w -> { outer: M -> f(shift(w, outer)) } }, TracedT.narrow(v).run))
    }
}
