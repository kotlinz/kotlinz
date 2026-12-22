package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fx
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

/**
 * A computation producing a value [A] together with an accumulated log [W].
 *
 * [run] holds `(value, log)`. [logMonoid] supplies the identity and combines logs during sequencing.
 *
 * Instances: [WriterFunctor], [WriterApplicative], [WriterMonad], [WriterApplicativeOps],
 * [WriterMonadOps], [WriterMonadWriter].
 *
 * ```kotlin
 * val type = StringMonoid::class.java
 * val w = Writer.tell(type, StringMonoid("start;")) bind { Writer.writer(type, Pair(42, StringMonoid("done;"))) }
 * w.run   // Pair(42, StringMonoid("start;done;"))
 * ```
 */
class Writer<W, A> internal constructor(
    val logMonoid: MonoidOf<W>,
    private val logClass: Class<W>?,
    val run: Pair<A, W>
) : K2<Writer.T, W, A> {
    constructor(logMonoid: MonoidOf<W>, run: Pair<A, W>) : this(logMonoid, null, run)

    /** Creates a class-backed writer using the supplied Monoid class. */
    constructor(type: Class<W>, run: Pair<A, W>) :
        this(MonoidOf.fromLegacyClass(type), type, run)

    /** The Monoid class for a class-backed writer. Throws for dictionary-backed writers. */
    val type: Class<W> get() = checkNotNull(logClass) { "This writer uses a monoid dictionary" }
    /** Higher-kinded witness for [Writer]. */
    class T

    companion object {
        operator fun <W: Monoid<*, W>, A> invoke(type: Class<W>, run: Pair<A, W>): Writer<W, A> =
            Writer(MonoidOf.fromClass(type), type, run)

        fun <W> instance(logMonoid: MonoidOf<W>): MonadWriter<K1<T, W>, W> = WriterInstance(logMonoid)

        fun <W, A> pure(logMonoid: MonoidOf<W>, v: A): Writer<W, A> = WriterInstance(logMonoid).pure(v)

        fun <W, A> join(logMonoid: MonoidOf<W>, v: K1<K1<T, W>, K1<K1<T, W>, A>>): Writer<W, A> =
            WriterInstance(logMonoid).join(v)

        fun <W, A> fx(logMonoid: MonoidOf<W>, block: suspend MonadScope<K1<T, W>>.() -> A): Writer<W, A> =
            narrow(instance(logMonoid).fx(block))

        fun <W, A> writer(logMonoid: MonoidOf<W>, v: Pair<A, W>): Writer<W, A> = Writer(logMonoid, v)

        fun <W> tell(logMonoid: MonoidOf<W>, w: W): Writer<W, Unit> = writer(logMonoid, Pair(Unit, w))

        /** Downcasts a higher-kinded value to [Writer]. */
        fun <W, A> narrow(v: K1<K1<T, W>, A>) = v as Writer<W, A>

        // Monad
        /** Wraps [v] with an empty log. */
        fun <W: Monoid<*, W>, A> pure(type: Class<W>, v: A): Writer<W, A> = monad(type).pure(v)
        /** Flattens a nested writer, combining both logs. */
        fun <W: Monoid<*, W>, A> join(type: Class<W>, v: K1<K1<T, W>, K1<K1<T, W>, A>>): Writer<W, A> = monad(type).join(v)
        private fun <W: Monoid<*, W>> monad(type: Class<W>) = object: WriterMonad<W> { override val type = type }
        /** Runs a monad comprehension block in the [Writer] monad. */
        fun <W: Monoid<*, W>, A> fx(type: Class<W>, block: suspend MonadScope<K1<T, W>>.() -> A): Writer<W, A> = narrow(monad(type).fx(block))

        // ApplicativeOps
        /** Lifts a unary function into [Writer] applicatively. */
        fun <W: Monoid<*, W>, A, B> liftA(type: Class<W>, f: (A) -> B) = applicativeOps(type).liftA(f)
        /** Lifts a binary function into [Writer] applicatively. */
        fun <W: Monoid<*, W>, A, B, C> liftA2(type: Class<W>, f: (A, B) -> C) = applicativeOps(type).liftA2(f)
        /** Lifts a ternary function into [Writer] applicatively. */
        fun <W: Monoid<*, W>, A, B, C, D> liftA3(type: Class<W>, f: (A, B, C) -> D) = applicativeOps(type).liftA3(f)
        private fun <W: Monoid<*, W>> applicativeOps(type: Class<W>) = object: WriterApplicativeOps<W> { override val type = type }

        // MonadOps
        /** Lifts a unary function into [Writer] monadically. */
        fun <W: Monoid<*, W>, A, B> liftM(type: Class<W>, f: (A) -> B) = monadOps(type).liftM(f)
        /** Lifts a binary function into [Writer] monadically. */
        fun <W: Monoid<*, W>, A, B, C> liftM2(type: Class<W>, f: (A,  B) -> C) =  monadOps(type).liftM2(f)
        /** Lifts a ternary function into [Writer] monadically. */
        fun <W: Monoid<*, W>, A, B, C, D> liftM3(type: Class<W>, f: (A, B, C) -> D) =  monadOps(type).liftM3(f)
        private fun <W: Monoid<*, W>> monadOps(type: Class<W>) = object: WriterMonadOps<W> { override val type = type }

        // MonadWriter
        /** Creates a writer from a `(value, log)` pair. */
        fun <W: Monoid<*, W>, A> writer(type: Class<W>, v: Pair<A, W>): Writer<W, A> = monadWriter(type).writer(v)
        /** Appends [w] to the log and returns [Unit]. */
        fun <W: Monoid<*, W>> tell(type: Class<W>, w: W): Writer<W, Unit> = monadWriter(type).tell(w)
        private fun <W: Monoid<*, W>> monadWriter(type: Class<W>) = object: WriterMonadWriter<W> { override val type = type }
    }

    // Monad
    /** Maps the value, keeping the log. */
    infix fun <B> fmap(f: (A) -> B): Writer<W, B> = monad.fmap(f, this)
    /** Applies the function in [f], combining logs. */
    infix fun <B> ap(f: Writer<W, (A) -> B>): Writer<W, B> = monad.ap(f, this)
    /** Sequences [f], combining logs. */
    infix fun <B> bind(f: (A) -> Writer<W, B>): Writer<W, B> = monad.bind(f, this)
    private val monad = WriterInstance(logMonoid, logClass)

    internal fun <B> mapRun(f: (Pair<A, W>) -> Pair<B, W>): Writer<W, B> =
        Writer(logMonoid, logClass, f(run))

    // MonadWriter
    /** Exposes the log alongside the value. */
    fun listen(): Writer<W, Pair<A, W>> = monad.listen(this)
    /** Transforms the log with [f]. */
    infix fun censor(f: (W) -> W): Writer<W, A> = narrow(monad.censor(f, this))

    /** Maps the log before the value, using the mapped log's class for sequencing. */
    fun <V: Monoid<*, V>, B> bimap(f: (W) -> V, g: (A) -> B): Writer<V, B> {
        val mapped = mapComponents(f, g)
        return Writer(mapped.second.javaClass, mapped)
    }
    /** Maps the log before the value, using the supplied dictionary for sequencing. */
    fun <V, B> bimap(logMonoid: MonoidOf<V>, f: (W) -> V, g: (A) -> B): Writer<V, B> =
        Writer(logMonoid, mapComponents(f, g))

    /** Maps the log using the supplied dictionary. */
    fun <V> first(logMonoid: MonoidOf<V>, f: (W) -> V): Writer<V, A> = bimap(logMonoid, f) { it }

    /** Maps the log. */
    infix fun <V: Monoid<*, V>> first(f: (W) -> V): Writer<V, A> = bimap(f) { it }
    /** Maps the value, keeping the log. */
    infix fun <B> second(g: (A) -> B): Writer<W, B> = fmap(g)

    /** Two writers are equal when their `(value, log)` pairs are equal. */
    override fun equals(other: Any?): Boolean = other is Writer<*, *> && run == other.run
    override fun hashCode(): Int = run.hashCode()
    override fun toString(): String = "Writer(run=$run)"

    internal fun <B> mapResult(f: (A) -> B): Writer<W, B> =
        Writer(logMonoid, logClass, Pair(f(run.first), run.second))

    private fun <V, B> mapComponents(f: (W) -> V, g: (A) -> B): Pair<B, V> {
        val (value, log) = run
        val mappedLog = f(log)
        return Pair(g(value), mappedLog)
    }
}
