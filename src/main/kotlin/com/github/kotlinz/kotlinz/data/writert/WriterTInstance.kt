package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadTrans
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

internal open class WriterTInstance<F, W>(
    private val monad: Monad<F>,
    private val logMonoid: MonoidOf<W>,
    private val type: Class<W>? = null
) : MonadWriter<K2<WriterT.T, F, W>, W>, MonadTrans<F, K2<WriterT.T, F, W>> {
    override fun <A, B> fmap(f: (A) -> B, v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, B> {
        val run = monad.fmap({ (a, w): Pair<A, W> -> Pair(f(a), w) }, WriterT.narrow(v).run)
        return WriterT(monad, logMonoid, type, run)
    }

    override fun <A> pure(v: A): WriterT<F, W, A> = WriterT(monad, logMonoid, type, monad.pure(Pair(v, logMonoid.empty)))

    override fun <A, B> ap(f: K1<K2<WriterT.T, F, W>, (A) -> B>, v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, B> {
        val run = monad.bind({ (g, w1): Pair<(A) -> B, W> ->
            monad.fmap({ (a, w2): Pair<A, W> -> Pair(g(a), logMonoid.combine(w1, w2)) }, WriterT.narrow(v).run)
        }, WriterT.narrow(f).run)
        return WriterT(monad, logMonoid, type, run)
    }

    override fun <A> join(v: K1<K2<WriterT.T, F, W>, K1<K2<WriterT.T, F, W>, A>>): WriterT<F, W, A> = bind({ it }, v)

    override fun <A, B> bind(f: (A) -> K1<K2<WriterT.T, F, W>, B>, v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, B> {
        val run = monad.bind({ (a, w1): Pair<A, W> ->
            monad.fmap({ (b, w2): Pair<B, W> -> Pair(b, logMonoid.combine(w1, w2)) }, WriterT.narrow(f(a)).run)
        }, WriterT.narrow(v).run)
        return WriterT(monad, logMonoid, type, run)
    }

    override fun <A> writer(v: Pair<A, W>): WriterT<F, W, A> = WriterT(monad, logMonoid, type, monad.pure(v))

    override fun <A> listen(v: K1<K2<WriterT.T, F, W>, A>): WriterT<F, W, Pair<A, W>> {
        val run = monad.fmap({ (a, w): Pair<A, W> -> Pair(Pair(a, w), w) }, WriterT.narrow(v).run)
        return WriterT(monad, logMonoid, type, run)
    }

    override fun <A> pass(v: K1<K2<WriterT.T, F, W>, Pair<A, (W) -> W>>): WriterT<F, W, A> {
        val run = monad.fmap({ (pair, w): Pair<Pair<A, (W) -> W>, W> -> Pair(pair.first, pair.second(w)) }, WriterT.narrow(v).run)
        return WriterT(monad, logMonoid, type, run)
    }

    override fun tell(w: W): WriterT<F, W, Unit> = writer(Pair(Unit, w))

    override fun <A> lift(v: K1<F, A>): WriterT<F, W, A> {
        return WriterT(monad, logMonoid, type, monad.fmap({ a -> Pair(a, logMonoid.empty) }, v))
    }
}
