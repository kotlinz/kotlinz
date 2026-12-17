package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

/** MonadWriter instance for [WriterT]. */
interface WriterTMonadWriter<F, W: Monoid<*, W>> : MonadWriter<K2<WriterT.T, F, W>, W>, WriterTMonad<F, W> {
    override fun <A> writer(v: Pair<A, W>): WriterT<F, W, A> =
        instance().writer(v)

    override fun <A> listen(v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, Pair<A, W>> =
        instance().listen(v)

    override fun <A> pass(v: K1<K2<WriterT.T, F, W>, Pair<A, (W) -> W>>): WriterT<F, W, A> =
        instance().pass(v)

    override fun tell(w: W): WriterT<F, W, Unit> = writer(Pair(Unit, w))

    private fun instance() = WriterTInstance(monad, MonoidOf.fromClass(type), type)
}
