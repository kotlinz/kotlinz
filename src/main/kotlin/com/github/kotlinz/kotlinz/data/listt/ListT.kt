package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fxReplay
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadIO
import com.github.kotlinz.kotlinz.type.monad.MonadRec

/** One step of a [ListT]: `None` at the end, or the next element with the rest of the stream. */
typealias ListTStep<F, A> = Maybe<Pair<A, ListT<F, A>>>

private typealias ListTSegments<F, A> = Segments<ListTSegment<F, A>>

private sealed interface ListTSegment<F, A> {
    class Step<F, A>(val run: () -> K1<F, ListTStep<F, A>>) : ListTSegment<F, A>
    class Deferred<F, A>(val build: () -> ListT<F, A>) : ListTSegment<F, A>
}

/**
 * "ListT done right": an effectful stream whose every step is an `F<Maybe<Pair<A, ListT<F, A>>>>`.
 *
 * Unlike `F<List<A>>`, effects are interleaved with elements, so the stream is lazy, can be infinite,
 * and the monad laws hold for every base monad [F]. Steps are built on demand from a thunk, which also
 * makes infinite streams over strict monads such as `Identity` possible (see [defer]).
 *
 * Instances: Functor, Applicative, Monad, Alternative, MonadPlus, MonadTrans, MonadIO.
 *
 * ```kotlin
 * val io = object : IOMonad {}
 * val xs = ListT.fromList(io, listOf(1, 2, 3)) bind { x -> ListT.lift(io, IO { println(x); x * 10 }) }
 * IO.narrow(xs.take(2).toList()).unsafeRun() // prints 1, 2 and returns [10, 20]
 * ```
 *
 * @property monad the underlying monad instance.
 */
class ListT<F, A> private constructor(
    val monad: Monad<F>,
    private val sourceSegments: ListTSegments<F, A>,
    private val limit: Int? = null
) : K2<ListT.T, F, A> {
    constructor(monad: Monad<F>, step: () -> K1<F, ListTStep<F, A>>) : this(monad, Segments.Single(ListTSegment.Step(step)))

    /** Witness type used to encode `ListT` as a higher-kinded `K2<ListT.T, F, A>`. */
    class T

    /** The first step of the stream; built anew on every access. */
    val run: K1<F, ListTStep<F, A>> get() = runSegments(segments)

    companion object {
        /** Downcasts a higher-kinded value back to [ListT]. */
        fun <F, A> narrow(v: K1<K1<T, F>, A>): ListT<F, A> = v as ListT<F, A>

        // Monad
        /** A one-element stream. */
        fun <F, A> pure(monad: Monad<F>, v: A): ListT<F, A> = instance(monad).pure(v)
        /** Flattens a stream of streams. */
        fun <F, A> join(monad: Monad<F>, v: K1<K1<T, F>, K1<K1<T, F>, A>>): ListT<F, A> = instance(monad).join(v)
        /** Builds a stream with monad comprehension syntax; the block is replayed for every element. */
        fun <F, A> fx(monad: Monad<F>, block: suspend MonadScope<K1<T, F>>.() -> A): ListT<F, A> = narrow(instance(monad).fxReplay(block))

        // Construction
        /** The empty stream. */
        fun <F, A> empty(monad: Monad<F>): ListT<F, A> = ListT(monad) { monad.pure(Maybe.None()) }
        /** Prepends [head] to [tail]. */
        fun <F, A> cons(monad: Monad<F>, head: A, tail: ListT<F, A>): ListT<F, A> = ListT(monad) { monad.pure(Maybe.Just(Pair(head, tail))) }
        /** Snapshots [values] and builds stream steps on demand. */
        fun <F, A> fromList(monad: Monad<F>, values: List<A>): ListT<F, A> {
            val snapshot = ArrayList(values)
            fun stepAt(index: Int): ListT<F, A> = ListT(monad) {
                monad.pure(
                    if (index == snapshot.size) Maybe.None()
                    else Maybe.Just(snapshot[index] to stepAt(index + 1))
                )
            }
            return stepAt(0)
        }
        /** Builds the stream lazily on first step; needed for recursive or infinite streams. */
        fun <F, A> defer(monad: Monad<F>, f: () -> ListT<F, A>): ListT<F, A> =
            ListT(monad, Segments.Single(ListTSegment.Deferred(f)))

        // Transformer
        /**
         * Lifts [v] to yield one element per successful branch of the base [monad].
         *
         * [toList] preserves the base branches, collecting a singleton list in each one.
         * With a `ListK` base, lifting `listKOf(1, 2)` and collecting yields a `ListK` with
         * value `[[1], [2]]`. With an `Identity` base, lifting `Identity(1)` yields `Identity([1])`
         * after collection.
         */
        fun <F, A> lift(monad: Monad<F>, v: K1<F, A>): ListT<F, A> = instance(monad).lift(v)
        /** Lifts an [IO] computation through the base monad's MonadIO instance. */
        fun <F, A> liftIO(monad: MonadIO<F>, v: IO<A>): ListT<F, A> = object : ListTMonadIO<F> { override val monad = monad }.liftIO(v)

        private fun <F> instance(monad: Monad<F>) = object : ListTMonadTrans<F>, ListTMonadPlus<F> { override val monad = monad }
    }

    // Monad
    /** Applies [f] to every element. */
    infix fun <B> fmap(f: (A) -> B): ListT<F, B> = instance().fmap(f, this)
    /** Applies every function of [f] to every element. */
    infix fun <B> ap(f: ListT<F, (A) -> B>): ListT<F, B> = instance().ap(f, this)
    /** Maps each element to a stream and concatenates the results. */
    infix fun <B> bind(f: (A) -> ListT<F, B>): ListT<F, B> = instance().bind(f, this)

    // Alternative
    /** Concatenates this stream with [other]; same as [concat]. */
    infix fun orElse(other: ListT<F, A>): ListT<F, A> = instance().orElse(this, other)

    /** Concatenates this stream with [other]. */
    infix fun concat(other: ListT<F, A>): ListT<F, A> = ListT(monad, segments + other.segments)

    /** Keeps at most the first [n] elements, without running the steps after them. */
    fun take(n: Int): ListT<F, A> = when {
        n <= 0 -> empty(monad)
        limit != null && n >= limit -> this
        else -> ListT(monad, sourceSegments, n)
    }

    /**
     * Runs the whole stream and collects its elements in order; diverges on infinite streams.
     * Collection uses stack-safe recursion when the base monad implements [MonadRec].
     */
    fun toList(): K1<F, List<A>> =
        if (monad is MonadRec<F>) collectRec(monad) else collect(Chain())

    internal fun split(): Pair<() -> K1<F, ListTStep<F, A>>, ListT<F, A>?> {
        val (first, rest) = nextStep(segments)
        return first to rest?.let { ListT(monad, it) }
    }

    private val segments: ListTSegments<F, A> = if (limit == null) sourceSegments else Segments.Single(
        ListTSegment.Step {
            monad.fmap({ step: ListTStep<F, A> ->
                step fmap { (head, tail) -> head to tail.take(limit - 1) }
            }, runSegments(sourceSegments))
        }
    )

    private tailrec fun nextStep(
        segments: ListTSegments<F, A>,
        suffix: ListTSegments<F, A>? = null
    ): Pair<() -> K1<F, ListTStep<F, A>>, ListTSegments<F, A>?> {
        val (first, rest) = segments.uncons(suffix)
        return when (first) {
            is ListTSegment.Step -> first.run to rest
            is ListTSegment.Deferred -> nextStep(first.build().segments, rest)
        }
    }

    private fun runSegments(segments: ListTSegments<F, A>): K1<F, ListTStep<F, A>> {
        val (first, rest) = nextStep(segments)
        val initial = first()
        if (rest == null) return initial
        return if (monad is MonadRec<F>) {
            monad.tailRecM(rest.prepend(ListTSegment.Step { initial }), ::advanceSegments)
        } else {
            monad.bind({ step: ListTStep<F, A> ->
                when (step) {
                    is Maybe.Just -> monad.pure(withRemaining(step, rest))
                    is Maybe.None -> runSegments(rest)
                }
            }, initial)
        }
    }

    private fun advanceSegments(
        segments: ListTSegments<F, A>
    ): K1<F, Either<ListTSegments<F, A>, ListTStep<F, A>>> {
        val (first, rest) = nextStep(segments)
        return monad.fmap({ step: ListTStep<F, A> ->
            when (step) {
                is Maybe.Just -> Either.Right(withRemaining(step, rest))
                is Maybe.None -> if (rest == null) Either.Right(step) else Either.Left(rest)
            }
        }, first())
    }

    private fun withRemaining(step: Maybe.Just<Pair<A, ListT<F, A>>>, rest: ListTSegments<F, A>?): ListTStep<F, A> {
        if (rest == null) return step
        val (head, tail) = step.value
        return Maybe.Just(head to ListT(tail.monad, tail.segments + rest))
    }

    private fun collectRec(base: MonadRec<F>): K1<F, List<A>> {
        val first = run
        val start = ListT(monad) { first }
        return base.tailRecM(start to Chain<A>()) { (stream, values) ->
            stream.monad.fmap({ step: ListTStep<F, A> ->
                when (step) {
                    is Maybe.Just -> Either.Left(step.value.second to values.append(step.value.first))
                    is Maybe.None -> Either.Right(values.toList())
                }
            }, stream.run)
        }
    }

    private fun collect(values: Chain<A>): K1<F, List<A>> = monad.bind({ s: ListTStep<F, A> ->
        when (s) {
            is Maybe.Just -> s.value.second.collect(values.append(s.value.first))
            is Maybe.None -> monad.pure(values.toList())
        }
    }, run)

    private fun instance() = object : ListTMonadTrans<F>, ListTMonadPlus<F> { override val monad = this@ListT.monad }
}

// Shared subtrees can represent arbitrarily many steps without storing a count.
private sealed class Segments<T> {
    class Single<T>(val step: T) : Segments<T>()
    class Concat<T>(val left: Segments<T>, val right: Segments<T>) : Segments<T>()

    fun prepend(step: T): Segments<T> = Single(step) + this
    operator fun plus(other: Segments<T>): Segments<T> = Concat(this, other)
}

private tailrec fun <T> Segments<T>.uncons(suffix: Segments<T>?): Pair<T, Segments<T>?> = when (this) {
    is Segments.Single -> step to suffix
    is Segments.Concat -> left.uncons(if (suffix == null) right else right + suffix)
}
