package com.github.kotlinz.kotlinz.data.accumt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fx
import com.github.kotlinz.kotlinz.syntax.fxReplay
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadIO
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/**
 * Accumulation monad transformer: append-only state of type `W` with operations supplied by [logMonoid] over a monad `F`.
 *
 * [run] receives everything accumulated so far and returns the value plus only the newly [add]ed output.
 * Unlike a writer, the accumulated output can be read back with [look]; unlike a state, it can only grow.
 * Instances: [AccumTFunctor], [AccumTApplicative], [AccumTMonad], [AccumTMonadTrans], [AccumTMonadIO] and [AccumTMFunctor].
 *
 * ```kotlin
 * val identity = object : IdentityMonad {}
 * val strings = MonoidOf("") { a, b -> a + b }
 * val program = AccumT.add(identity, strings, "a") bind { AccumT.look(identity, strings) }
 * program.run(">") // Identity(Pair(">a", "a"))
 * ```
 *
 * @property monad the underlying monad instance.
 * @property logMonoid the identity and combination operation for the accumulated output.
 * @property run the wrapped function from accumulated output to value and new output.
 */
class AccumT<F, W, A>(
    val monad: Monad<F>,
    val logMonoid: MonoidOf<W>,
    val run: (W) -> K1<F, Pair<A, W>>
) : K3<AccumT.T, F, W, A> {
    constructor(monad: Monad<F>, type: Class<W>, run: (W) -> K1<F, Pair<A, W>>) :
        this(monad, MonoidOf.fromLegacyClass(type), run)

    /** The Monoid class for class-backed computations. Throws for dictionary-backed computations. */
    val type: Class<W> get() = checkNotNull(logMonoid.sourceClass) { "This computation uses a monoid dictionary" }

    /** Higher-kinded witness tag for [AccumT]. */
    class T

    companion object {
        /** Downcasts a higher-kinded value back to [AccumT]. */
        fun <F, W, A> narrow(v: K1<K2<T, F, W>, A>): AccumT<F, W, A> = v as AccumT<F, W, A>

        // Monad
        /** Returns [v] without adding output. */
        fun <F, W: Monoid<*, W>, A> pure(monad: Monad<F>, type: Class<W>, v: A): AccumT<F, W, A> = pure(monad, MonoidOf.fromClass(type), v)
        fun <F, W, A> pure(monad: Monad<F>, logMonoid: MonoidOf<W>, v: A): AccumT<F, W, A> = instance(monad, logMonoid).pure(v)
        /** Flattens a nested [AccumT]. */
        fun <F, W: Monoid<*, W>, A> join(monad: Monad<F>, type: Class<W>, v: K1<K2<T, F, W>, K1<K2<T, F, W>, A>>): AccumT<F, W, A> = join(monad, MonoidOf.fromClass(type), v)
        fun <F, W, A> join(monad: Monad<F>, logMonoid: MonoidOf<W>, v: K1<K2<T, F, W>, K1<K2<T, F, W>, A>>): AccumT<F, W, A> = instance(monad, logMonoid).join(v)
        /** Requires a base monad that calls its bind callback at most once per bind. Use [fxReplay] for branching monads. */
        fun <F, W: Monoid<*, W>, A> fx(monad: Monad<F>, type: Class<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): AccumT<F, W, A> = fx(monad, MonoidOf.fromClass(type), block)

        /** Requires a base monad that calls its bind callback at most once per bind. Use [fxReplay] for branching monads. */
        fun <F, W, A> fx(monad: Monad<F>, logMonoid: MonoidOf<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): AccumT<F, W, A> = narrow(instance(monad, logMonoid).fx(block))

        /**
         * Builds an AccumT comprehension over a branching base monad.
         * The block is replayed for each bound value, so keep it deterministic and free of side effects outside the monad.
         */
        fun <F, W: Monoid<*, W>, A> fxReplay(monad: Monad<F>, type: Class<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): AccumT<F, W, A> =
            fxReplay(monad, MonoidOf.fromClass(type), block)

        /**
         * Builds an AccumT comprehension over a branching base monad.
         * The block is replayed for each bound value, so keep it deterministic and free of side effects outside the monad.
         */
        fun <F, W, A> fxReplay(monad: Monad<F>, logMonoid: MonoidOf<W>, block: suspend MonadScope<K2<T, F, W>>.() -> A): AccumT<F, W, A> =
            narrow(instance(monad, logMonoid).fxReplay(block))

        // Primitives
        /** Returns everything accumulated so far. */
        fun <F, W: Monoid<*, W>> look(monad: Monad<F>, type: Class<W>): AccumT<F, W, W> = look(monad, MonoidOf.fromClass(type))
        fun <F, W> look(monad: Monad<F>, logMonoid: MonoidOf<W>): AccumT<F, W, W> = looks(monad, logMonoid) { it }
        /** Returns a projection of everything accumulated so far. */
        fun <F, W: Monoid<*, W>, A> looks(monad: Monad<F>, type: Class<W>, f: (W) -> A): AccumT<F, W, A> = looks(monad, MonoidOf.fromClass(type), f)
        fun <F, W, A> looks(monad: Monad<F>, logMonoid: MonoidOf<W>, f: (W) -> A): AccumT<F, W, A> = accum(monad, logMonoid) { w -> Pair(f(w), logMonoid.empty) }
        /** Appends [w] to the accumulated output. */
        fun <F, W: Monoid<*, W>> add(monad: Monad<F>, type: Class<W>, w: W): AccumT<F, W, Unit> = add(monad, MonoidOf.fromClass(type), w)
        fun <F, W> add(monad: Monad<F>, logMonoid: MonoidOf<W>, w: W): AccumT<F, W, Unit> = accum(monad, logMonoid) { Pair(Unit, w) }
        /** Embeds a pure function from the accumulated output to a value and new output. */
        fun <F, W: Monoid<*, W>, A> accum(monad: Monad<F>, type: Class<W>, f: (W) -> Pair<A, W>): AccumT<F, W, A> = accum(monad, MonoidOf.fromClass(type), f)
        fun <F, W, A> accum(monad: Monad<F>, logMonoid: MonoidOf<W>, f: (W) -> Pair<A, W>): AccumT<F, W, A> = AccumT(monad, logMonoid) { w -> monad.pure(f(w)) }

        // Transformer
        /** Lifts an inner computation without adding output. */
        fun <F, W: Monoid<*, W>, A> lift(monad: Monad<F>, type: Class<W>, v: K1<F, A>): AccumT<F, W, A> = lift(monad, MonoidOf.fromClass(type), v)
        fun <F, W, A> lift(monad: Monad<F>, logMonoid: MonoidOf<W>, v: K1<F, A>): AccumT<F, W, A> = instance(monad, logMonoid).lift(v)
        /** Lifts an [IO] computation through the base monad's MonadIO instance. */
        fun <F, W: Monoid<*, W>, A> liftIO(monad: MonadIO<F>, type: Class<W>, v: IO<A>): AccumT<F, W, A> = liftIO(monad, MonoidOf.fromClass(type), v)
        fun <F, W, A> liftIO(monad: MonadIO<F>, logMonoid: MonoidOf<W>, v: IO<A>): AccumT<F, W, A> = lift(monad, logMonoid, monad.liftIO(v))

        private fun <F, W> instance(monad: Monad<F>, logMonoid: MonoidOf<W>) = object: AccumTMonadTransWithMonoid<F, W> {
            override val monad = monad
            override val logMonoid = logMonoid
        }
    }

    // Monad
    /** Maps the value. */
    infix fun <B> fmap(f: (A) -> B): AccumT<F, W, B> = mapResult(monad, f)
    /** Applies the function produced by [f]; the value side sees the output added by [f]. */
    infix fun <B> ap(f: AccumT<F, W, (A) -> B>): AccumT<F, W, B> = instance().ap(f, this)
    /** Sequences [f]; it sees the output added by this computation. */
    infix fun <B> bind(f: (A) -> AccumT<F, W, B>): AccumT<F, W, B> = instance().bind(f, this)

    // MFunctor
    /** Swaps the base monad using [nt]; [target] is the monad of the new base. */
    fun <G> hoist(target: Monad<G>, nt: NaturalTransformation<F, G>): AccumT<G, W, A> =
        AccumT(target, logMonoid) { w -> nt(run(w)) }

    /** Runs from accumulated output [w] and returns only the value. */
    fun eval(w: W): K1<F, A> = monad.fmap({ pair: Pair<A, W> -> pair.first }, run(w))
    /** Runs from accumulated output [w] and returns only the newly added output. */
    fun exec(w: W): K1<F, W> = monad.fmap({ pair: Pair<A, W> -> pair.second }, run(w))

    @Deprecated("Retains the JVM signature for callers compiled against the bounded output type.", level = DeprecationLevel.HIDDEN)
    @Suppress("UNCHECKED_CAST")
    fun eval(w: Monoid<*, *>): K1<F, A> = eval(w as W)

    @Deprecated("Retains the JVM signature for callers compiled against the bounded output type.", level = DeprecationLevel.HIDDEN)
    @Suppress("UNCHECKED_CAST")
    fun exec(w: Monoid<*, *>): K1<F, W> = exec(w as W)

    internal fun <B> mapResult(base: Monad<F>, f: (A) -> B): AccumT<F, W, B> =
        AccumT(base, logMonoid) { w -> base.fmap({ (a, output) -> Pair(f(a), output) }, run(w)) }

    private fun instance() = instance(monad, logMonoid)
}
