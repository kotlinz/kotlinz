package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.monad.MonadRec

private typealias Stream<F> = ListT<F, Any?>
private typealias Binds<F> = Chain<(Any?) -> Stream<F>>
private typealias Progress<F> = Either<Stream<F>?, ListTStep<F, Any?>>

// Intermediate types vary, but each function consumes exactly the preceding stream's element type.
@Suppress("UNCHECKED_CAST")
internal fun <F, A, B> ListT<F, A>.bindRec(base: MonadRec<F>, f: (A) -> ListT<F, B>): ListT<F, B> =
    ListT(base, ListTBind(base, this as Stream<F>, Chain.one(f as (Any?) -> Stream<F>))) as ListT<F, B>

private class ListTBind<F>(
    private val base: MonadRec<F>,
    private val source: Stream<F>,
    private val binds: Binds<F>
) : () -> K1<F, ListTStep<F, Any?>> {
    override fun invoke(): K1<F, ListTStep<F, Any?>> {
        val initial = advance(source, binds, null)
        return base.tailRecM<Stream<F>?, ListTStep<F, Any?>>(null) { stream ->
            if (stream == null) initial else advance(stream, Chain.empty(), null)
        }
    }

    // Descend through nested binds without invoking them. Sibling segments keep their own scope.
    private tailrec fun advance(stream: Stream<F>, pending: Binds<F>, rest: Stream<F>?): K1<F, Progress<F>> {
        val (first, siblings) = stream.split()
        val later = siblings?.let { applyBinds(it, pending).followedBy(rest) } ?: rest
        return if (first is ListTBind<F>) advance(first.source, first.binds + pending, later)
        else base.fmap({ step: ListTStep<F, Any?> ->
            when (step) {
                is Maybe.None -> if (later == null) Either.Right(Maybe.None()) else Either.Left(later)
                is Maybe.Just -> resume(step.value, pending, later)
            }
        }, first())
    }

    private fun resume(pair: Pair<Any?, Stream<F>>, pending: Binds<F>, rest: Stream<F>?): Progress<F> {
        val (head, tail) = pair
        val later = applyBinds(tail, pending).followedBy(rest)
        if (pending.isEmpty()) return Either.Right(Maybe.Just(head to later))
        val (f, remaining) = (pending.uncons() as Maybe.Just).value
        return Either.Left(applyBinds(f(head), remaining) concat later)
    }

    private fun applyBinds(stream: Stream<F>, pending: Binds<F>): Stream<F> =
        if (pending.isEmpty()) stream else ListT(base, ListTBind(base, stream, pending))

    private fun Stream<F>.followedBy(rest: Stream<F>?): Stream<F> = if (rest == null) this else this concat rest
}
