package com.github.kotlinz.kotlinz.data.readert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fx
import com.github.kotlinz.kotlinz.syntax.fxReplay
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadIO
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/**
 * Reader monad transformer: a function `(R) -> F<A>` for an underlying monad `F`.
 *
 * Use it to add a read-only environment to another effect such as IO or Maybe.
 * Has instances for Functor, Applicative, Monad, MonadReader and MonadTrans, all derived from the given [monad],
 * plus MFunctor.
 *
 * ```kotlin
 * val identity = object : IdentityMonad {}
 * val program = ReaderT.ask<Identity.T, Int>(identity) bind { r -> ReaderT.pure<Identity.T, Int, Int>(identity, r * 2) }
 * program.run(21) // Identity(42)
 * ```
 */
class ReaderT<F, R, A>(val monad: Monad<F>, val run: (R) -> K1<F, A>) : K3<ReaderT.T, F, R, A> {
    /** Higher-kinded witness tag for [ReaderT]. */
    class T

    companion object {
        /** Downcasts a higher-kinded value back to [ReaderT]. */
        fun <F, R, A> narrow(v: K1<K2<T, F, R>, A>): ReaderT<F, R, A> = v as ReaderT<F, R, A>

        // Monad
        /** Creates a [ReaderT] that ignores the environment and returns [v] in [monad]. */
        fun <F, R, A> pure(monad: Monad<F>, v: A): ReaderT<F, R, A> = instance<F, R>(monad).pure(v)
        /** Flattens a nested [ReaderT]. */
        fun <F, R, A> join(monad: Monad<F>, v: K1<K2<T, F, R>, K1<K2<T, F, R>, A>>): ReaderT<F, R, A> = instance<F, R>(monad).join(v)
        /**
         * Builds a [ReaderT] comprehension over a single-shot base monad, whose bind callback runs at most once per bind.
         * Use [fxReplay] for branching base monads.
         */
        fun <F, R, A> fx(monad: Monad<F>, block: suspend MonadScope<K2<T, F, R>>.() -> A): ReaderT<F, R, A> = narrow(instance<F, R>(monad).fx(block))

        /**
         * Builds a [ReaderT] comprehension over a branching base monad.
         * The block is replayed for each bound value, so keep it deterministic and free of side effects outside the monad.
         */
        fun <F, R, A> fxReplay(monad: Monad<F>, block: suspend MonadScope<K2<T, F, R>>.() -> A): ReaderT<F, R, A> =
            narrow(instance<F, R>(monad).fxReplay(block))

        // MonadReader
        /** Returns the environment itself. */
        fun <F, R> ask(monad: Monad<F>): ReaderT<F, R, R> = instance<F, R>(monad).ask()
        /** Creates a [ReaderT] from a pure function of the environment. */
        fun <F, R, A> reader(monad: Monad<F>, f: (R) -> A): ReaderT<F, R, A> = narrow(instance<F, R>(monad).reader(f))

        // Transformer
        /** Lifts an action of the underlying monad, ignoring the environment. */
        fun <F, R, A> lift(monad: Monad<F>, v: K1<F, A>): ReaderT<F, R, A> = instance<F, R>(monad).lift(v)
        /** Lifts an [IO] computation through the base monad's MonadIO instance. */
        fun <F, R, A> liftIO(monad: MonadIO<F>, v: IO<A>): ReaderT<F, R, A> = object: ReaderTMonadIO<F, R> { override val monad = monad }.liftIO(v)

        private fun <F, R> instance(monad: Monad<F>) = object: ReaderTMonadReader<F, R>, ReaderTMonadTrans<F, R> { override val monad = monad }
    }

    // Monad
    /** Maps the result value with [f]. */
    infix fun <B> fmap(f: (A) -> B): ReaderT<F, R, B> = instance().fmap(f, this)
    /** Applies the function produced by [f] to the result value. */
    infix fun <B> ap(f: ReaderT<F, R, (A) -> B>): ReaderT<F, R, B> = instance().ap(f, this)
    /** Sequences this computation with one that depends on its result. */
    infix fun <B> bind(f: (A) -> ReaderT<F, R, B>): ReaderT<F, R, B> = instance().bind(f, this)

    // MonadReader
    /** Runs this computation with an environment modified by [f]. */
    fun local(f: (R) -> R): ReaderT<F, R, A> = instance().local(f, this)

    // MFunctor
    /** Swaps the base monad using [nt]; [target] is the monad of the new base. */
    fun <G> hoist(target: Monad<G>, nt: NaturalTransformation<F, G>): ReaderT<G, R, A> {
        return object: ReaderTMFunctor<F, G, R> { override val target = target }.hoist(nt, this)
    }

    private fun instance() = object: ReaderTMonadReader<F, R> { override val monad = this@ReaderT.monad }
}
