package com.github.kotlinz.kotlinz.data.maybet

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Applicative instance for [MaybeT]; requires a `Monad<F>` for the underlying effect. */
interface MaybeTApplicative<F> : Applicative<K1<MaybeT.T, F>>, MaybeTFunctor<F> {
    override fun <A> pure(v: A): MaybeT<F, A> = MaybeT(monad, monad.pure(Maybe.Just(v)))

    override fun <A, B> ap(f: K1<K1<MaybeT.T, F>, (A) -> B>, v: K1<K1<MaybeT.T, F>, A>): MaybeT<F, B> {
        return chain(MaybeT.narrow(f)) { g -> fmap(g, v) }
    }
}

internal fun <F, A, B> MaybeTApplicative<F>.chain(v: MaybeT<F, A>, f: (A) -> MaybeT<F, B>): MaybeT<F, B> {
    val run = monad.bind({ m: Maybe<A> ->
        when (m) {
            is Maybe.Just -> f(m.value).run
            is Maybe.None -> monad.pure(Maybe.None<B>())
        }
    }, v.run)
    return MaybeT(monad, run)
}
