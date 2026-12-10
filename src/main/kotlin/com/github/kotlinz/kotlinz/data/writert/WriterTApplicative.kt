package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Applicative instance for [WriterT]. */
interface WriterTApplicative<F, W: Monoid<*, W>> : Applicative<K2<WriterT.T, F, W>>, WriterTFunctor<F, W> {
    override fun <A> pure(v: A): WriterT<F, W, A> =
        WriterTInstance(monad, MonoidOf.fromClass(type), type).pure(v)

    override fun <A, B> ap(f: K1<K2<WriterT.T, F, W>, (A) -> B>, v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, B> =
        WriterTInstance(monad, MonoidOf.fromClass(type), type).ap(f, v)
}
