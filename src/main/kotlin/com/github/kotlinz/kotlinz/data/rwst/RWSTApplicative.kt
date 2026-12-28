package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K4
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Class-backed RWSTApplicative instance. */
interface RWSTApplicative<F, R, W: Monoid<*, W>, S> : RWSTApplicativeWithMonoid<F, R, W, S>, RWSTFunctor<F, R, W, S>

/** Applicative instance for [RWST]; effects run function first, threading state and combining logs. */
interface RWSTApplicativeWithMonoid<F, R, W, S> : Applicative<K4<RWST.T, F, R, W, S>>, RWSTFunctorWithMonoid<F, R, W, S> {
    override fun <A> pure(v: A): RWST<F, R, W, S, A> = RWST(monad, logMonoid) { _, s -> monad.pure(Triple(v, s, logMonoid.empty)) }

    override fun <A, B> ap(f: K1<K4<RWST.T, F, R, W, S>, (A) -> B>, v: K1<K4<RWST.T, F, R, W, S>, A>): RWST<F, R, W, S, B> =
        chain(RWST.narrow(f), { RWST.narrow(v) }) { g, a -> g(a) }
}

internal fun <F, R, W, S, A, B, C> RWSTApplicativeWithMonoid<F, R, W, S>.chain(
    first: RWST<F, R, W, S, A>,
    next: (A) -> RWST<F, R, W, S, B>,
    result: (A, B) -> C
): RWST<F, R, W, S, C> = RWST(monad, logMonoid) { r, s ->
    monad.bind({ (a, s2, w1): Triple<A, S, W> ->
        monad.fmap({ (b, s3, w2): Triple<B, S, W> ->
            Triple(result(a, b), s3, logMonoid.combine(w1, w2))
        }, next(a).run(r, s2))
    }, first.run(r, s))
}
