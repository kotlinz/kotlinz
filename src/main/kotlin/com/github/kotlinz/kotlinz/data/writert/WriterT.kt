package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fx
import com.github.kotlinz.kotlinz.syntax.fxReplay
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MFunctor
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadError
import com.github.kotlinz.kotlinz.type.monad.MonadIO
import com.github.kotlinz.kotlinz.type.monad.MonadReader
import com.github.kotlinz.kotlinz.type.monad.MonadState
import com.github.kotlinz.kotlinz.type.monad.MonadTrans
import com.github.kotlinz.kotlinz.type.monad.MonadWriter
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/**
 * Writer monad transformer: a computation in the monad [F] that also accumulates a log [W].
 *
 * [run] is `F<(value, log)>`. [monad] is the underlying monad and [logMonoid] supplies
 * the log identity and combination. Use it to add logging to effectful computations.
 *
 * Instances: [WriterTFunctor], [WriterTApplicative], [WriterTMonad], [WriterTMonadWriter], [WriterTMonadTrans]
 * (all require a Monad for `F` and a Monoid log) and [WriterTMFunctor].
 *
 * ```kotlin
 * val identity = object : IdentityMonad {}
 * val type = StringMonoid::class.java
 * val w = WriterT.writer(identity, type, Pair(1, StringMonoid("a"))) bind { x ->
 *   WriterT.writer(identity, type, Pair(x + 1, StringMonoid("b")))
 * }
 * w.run   // Identity of Pair(2, StringMonoid("ab"))
 * ```
 */
class WriterT<F, W, A> internal constructor(
    val monad: Monad<F>,
    val logMonoid: MonoidOf<W>,
    private val logClass: Class<W>?,
    val run: K1<F, Pair<A, W>>
) : K3<WriterT.T, F, W, A> {
    constructor(monad: Monad<F>, logMonoid: MonoidOf<W>, run: K1<F, Pair<A, W>>) : this(monad, logMonoid, null, run)

    /** Creates a class-backed transformer using the supplied Monoid class. */
    constructor(monad: Monad<F>, type: Class<W>, run: K1<F, Pair<A, W>>) :
        this(monad, MonoidOf.fromLegacyClass(type), type, run)

    /** The Monoid class for a class-backed transformer. Throws for dictionary-backed transformers. */
    val type: Class<W> get() = checkNotNull(logClass) { "This transformer uses a monoid dictionary" }
    /** Higher-kinded witness for [WriterT]. */
    class T

    companion object {
        operator fun <F, W: Monoid<*, W>, A> invoke(monad: Monad<F>, type: Class<W>, run: K1<F, Pair<A, W>>): WriterT<F, W, A> =
            WriterT(monad, MonoidOf.fromClass(type), type, run)

        fun <F, W> instance(monad: Monad<F>, logMonoid: MonoidOf<W>): MonadWriter<K2<T, F, W>, W> =
            WriterTInstance(monad, logMonoid)

        /** Changes the base monad while preserving each source transformer's log dictionary and class. */
        fun <F, G, W> mFunctor(target: Monad<G>): MFunctor<F, G, K2<T, F, W>, K2<T, G, W>> =
            object : MFunctor<F, G, K2<T, F, W>, K2<T, G, W>> {
                override fun <A> hoist(nt: NaturalTransformation<F, G>, v: K1<K2<T, F, W>, A>): WriterT<G, W, A> =
                    narrow(v).hoist(target, nt)
            }

        /** Lifts base computations with the dictionary's empty log. */
        fun <F, W> monadTrans(monad: Monad<F>, logMonoid: MonoidOf<W>): MonadTrans<F, K2<T, F, W>> =
            WriterTInstance(monad, logMonoid)

        /** Lifts state operations from [monad] with empty logs. */
        fun <F, W, S> monadState(monad: MonadState<F, S>, logMonoid: MonoidOf<W>): MonadState<K2<T, F, W>, S> =
            object : WriterTInstance<F, W>(monad, logMonoid), MonadState<K2<T, F, W>, S> {
                override fun get(): WriterT<F, W, S> = lift(monad.get())
                override fun put(s: S): WriterT<F, W, Unit> = lift(monad.put(s))
                override fun <A> state(f: (S) -> Pair<A, S>): WriterT<F, W, A> = lift(monad.state(f))
            }

        /** Lifts reader operations from [monad], preserving the log when scoping the environment. */
        fun <F, W, R> monadReader(monad: MonadReader<F, R>, logMonoid: MonoidOf<W>): MonadReader<K2<T, F, W>, R> =
            object : WriterTInstance<F, W>(monad, logMonoid), MonadReader<K2<T, F, W>, R> {
                override fun ask(): WriterT<F, W, R> = lift(monad.ask())

                override fun <A> local(f: (R) -> R, v: K1<K2<T, F, W>, A>): WriterT<F, W, A> =
                    narrow(v).local(monad, f)
            }

        /** Lifts errors and recovery from [monad]. A failed branch loses its log. */
        fun <F, W, E> monadError(monad: MonadError<F, E>, logMonoid: MonoidOf<W>): MonadError<K2<T, F, W>, E> =
            object : WriterTInstance<F, W>(monad, logMonoid), MonadError<K2<T, F, W>, E> {
                override fun <A> raiseError(e: E): WriterT<F, W, A> = lift(monad.raiseError(e))

                override fun <A> handleErrorWith(f: (E) -> K1<K2<T, F, W>, A>, v: K1<K2<T, F, W>, A>): WriterT<F, W, A> =
                    narrow(v).handleErrorWith(monad, f)
            }

        /** Lifts IO through [monad] with an empty log. */
        fun <F, W> monadIO(monad: MonadIO<F>, logMonoid: MonoidOf<W>): MonadIO<K2<T, F, W>> =
            object : WriterTInstance<F, W>(monad, logMonoid), MonadIO<K2<T, F, W>> {
                override fun <A> liftIO(v: IO<A>): WriterT<F, W, A> = lift(monad.liftIO(v))
            }

        fun <F, W, A> pure(monad: Monad<F>, logMonoid: MonoidOf<W>, v: A): WriterT<F, W, A> =
            WriterTInstance(monad, logMonoid).pure(v)

        fun <F, W, A> join(monad: Monad<F>, logMonoid: MonoidOf<W>, v: K1<K2<T, F, W>, K1<K2<T, F, W>, A>>): WriterT<F, W, A> =
            WriterTInstance(monad, logMonoid).join(v)

        /** Requires a base monad that calls its bind callback at most once per bind. Use [fxReplay] for branching monads. */
        fun <F, W, A> fx(monad: Monad<F>, logMonoid: MonoidOf<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): WriterT<F, W, A> =
            narrow(instance(monad, logMonoid).fx(block))

        /**
         * Builds a WriterT comprehension over a branching base monad.
         * The block is replayed for each bound value, so keep it deterministic and free of side effects outside the monad.
         */
        fun <F, W, A> fxReplay(monad: Monad<F>, logMonoid: MonoidOf<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): WriterT<F, W, A> =
            narrow(instance(monad, logMonoid).fxReplay(block))

        fun <F, W, A> writer(monad: Monad<F>, logMonoid: MonoidOf<W>, v: Pair<A, W>): WriterT<F, W, A> =
            WriterT(monad, logMonoid, monad.pure(v))

        fun <F, W> tell(monad: Monad<F>, logMonoid: MonoidOf<W>, w: W): WriterT<F, W, Unit> =
            writer(monad, logMonoid, Pair(Unit, w))

        fun <F, W, A> lift(monad: Monad<F>, logMonoid: MonoidOf<W>, v: K1<F, A>): WriterT<F, W, A> =
            WriterTInstance(monad, logMonoid).lift(v)

        fun <F, W, A> liftIO(monad: MonadIO<F>, logMonoid: MonoidOf<W>, v: IO<A>): WriterT<F, W, A> =
            lift(monad, logMonoid, monad.liftIO(v))

        /** Downcasts a higher-kinded value to [WriterT]. */
        fun <F, W, A> narrow(v: K1<K2<T, F, W>, A>): WriterT<F, W, A> = v as WriterT<F, W, A>

        // Monad
        /** Wraps [v] with an empty log. */
        fun <F, W: Monoid<*, W>, A> pure(monad: Monad<F>, type: Class<W>, v: A): WriterT<F, W, A> = instance(monad, type).pure(v)
        /** Flattens a nested [WriterT], combining logs. */
        fun <F, W: Monoid<*, W>, A> join(monad: Monad<F>, type: Class<W>, v: K1<K2<T, F, W>, K1<K2<T, F, W>, A>>): WriterT<F, W, A> = instance(monad, type).join(v)
        /** Requires a base monad that calls its bind callback at most once per bind. Use [fxReplay] for branching monads. */
        fun <F, W: Monoid<*, W>, A> fx(monad: Monad<F>, type: Class<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): WriterT<F, W, A> = narrow(instance(monad, type).fx(block))

        /**
         * Builds a WriterT comprehension over a branching base monad.
         * The block is replayed for each bound value, so keep it deterministic and free of side effects outside the monad.
         */
        fun <F, W: Monoid<*, W>, A> fxReplay(monad: Monad<F>, type: Class<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): WriterT<F, W, A> =
            narrow(instance(monad, type).fxReplay(block))

        // MonadWriter
        /** Creates a [WriterT] from a `(value, log)` pair. */
        fun <F, W: Monoid<*, W>, A> writer(monad: Monad<F>, type: Class<W>, v: Pair<A, W>): WriterT<F, W, A> = instance(monad, type).writer(v)
        /** Appends [w] to the log and returns [Unit]. */
        fun <F, W: Monoid<*, W>> tell(monad: Monad<F>, type: Class<W>, w: W): WriterT<F, W, Unit> = instance(monad, type).tell(w)

        // Transformer
        /** Lifts an `F` computation into [WriterT] with an empty log. */
        fun <F, W: Monoid<*, W>, A> lift(monad: Monad<F>, type: Class<W>, v: K1<F, A>): WriterT<F, W, A> = instance(monad, type).lift(v)
        /** Lifts an [IO] computation through the base monad's MonadIO instance. */
        fun <F, W: Monoid<*, W>, A> liftIO(monad: MonadIO<F>, type: Class<W>, v: IO<A>): WriterT<F, W, A> {
            return object: WriterTMonadIO<F, W> {
                override val monad = monad
                override val type = type
            }.liftIO(v)
        }

        private fun <F, W: Monoid<*, W>> instance(monad: Monad<F>, type: Class<W>) = object: WriterTMonadWriter<F, W>, WriterTMonadTrans<F, W> {
            override val monad = monad
            override val type = type
        }
    }

    // Monad
    /** Maps the value, keeping the log. */
    infix fun <B> fmap(f: (A) -> B): WriterT<F, W, B> = instance().fmap(f, this)
    /** Applies the function in [f], combining logs. */
    infix fun <B> ap(f: WriterT<F, W, (A) -> B>): WriterT<F, W, B> = instance().ap(f, this)
    /** Sequences [f], combining logs. */
    infix fun <B> bind(f: (A) -> WriterT<F, W, B>): WriterT<F, W, B> = instance().bind(f, this)

    internal fun <B> mapRun(f: (Pair<A, W>) -> Pair<B, W>): WriterT<F, W, B> =
        WriterT(monad, logMonoid, logClass, monad.fmap(f, run))

    internal fun <R> local(reader: MonadReader<F, R>, f: (R) -> R): WriterT<F, W, A> =
        WriterT(monad, logMonoid, logClass, reader.local(f, run))

    internal fun <E> handleErrorWith(errors: MonadError<F, E>, f: (E) -> K1<K2<T, F, W>, A>): WriterT<F, W, A> =
        WriterT(monad, logMonoid, logClass, errors.handleErrorWith({ e -> narrow(f(e)).run }, run))

    // MonadWriter
    /** Exposes the log alongside the value. */
    fun listen(): WriterT<F, W, Pair<A, W>> = instance().listen(this)
    /** Transforms the log with [f]. */
    infix fun censor(f: (W) -> W): WriterT<F, W, A> = narrow(instance().censor(f, this))

    // MFunctor
    /** Swaps the base monad using [nt]; [target] is the monad of the new base. */
    fun <G> hoist(target: Monad<G>, nt: NaturalTransformation<F, G>): WriterT<G, W, A> =
        WriterT(target, logMonoid, logClass, nt(run))

    internal fun <B> mapResult(base: Monad<F>, f: (A) -> B): WriterT<F, W, B> =
        WriterT(base, logMonoid, logClass, base.fmap({ (value, log) -> Pair(f(value), log) }, run))

    private fun instance() = WriterTInstance(monad, logMonoid, logClass)

    /** Two transformers are equal when their underlying `F<(value, log)>` values are equal. */
    override fun equals(other: Any?): Boolean = other is WriterT<*, *, *> && run == other.run
    override fun hashCode(): Int = run.hashCode()
    override fun toString(): String = "WriterT(run=$run)"
}
