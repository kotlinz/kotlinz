package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadRec

internal typealias Step<F, A> = Maybe<Pair<A, LogicT<F, A>>>

internal fun <F, A> listSearch(monad: Monad<F>, values: List<A>): LogicT<F, A> {
    val snapshot = ArrayList(values)
    return object : LogicTFold<F, A>(monad) {
        override fun <R> fold(success: Success<F, A, R>, failure: Failure<F, R>): FoldStep<F, R> {
            fun step(index: Int): FoldStep<F, R> =
                if (index == snapshot.size) failure() else success(snapshot[index]) { FoldStep.More { step(index + 1) } }

            return step(0)
        }
    }
}

internal fun <F, A> deferLogic(monad: Monad<F>, f: () -> LogicT<F, A>): LogicT<F, A> = object : LogicTFold<F, A>(monad) {
    override fun <R> fold(success: Success<F, A, R>, failure: Failure<F, R>): FoldStep<F, R> =
        f().fold(success, failure)
}

internal fun <F, A> splitStep(v: LogicT<F, A>): LogicT<F, Step<F, A>> = object : LogicTFold<F, Step<F, A>>(v.monad) {
    override fun <R> fold(success: Success<F, Step<F, A>, R>, failure: Failure<F, R>): FoldStep<F, R> {
        // Keep pure splits on the trampoline when fairBind skips an empty branch.
        fun resume(step: FoldStep<F, Step<F, A>>): FoldStep<F, R> = when (step) {
            is FoldStep.Pure -> FoldStep.More { success(step.value, failure) }
            is FoldStep.More -> FoldStep.More { resume(step.next()) }
            is FoldStep.Done -> LogicT.lift(monad, step.result).fold(success, failure)
        }

        return resume(splitFold(v))
    }
}

private fun <F, A> splitFold(v: LogicT<F, A>): FoldStep<F, Step<F, A>> {
    if (v is SplitRemainder) return v.next()
    val m = v.monad
    return v.fold({ a, next -> FoldStep.Pure(m, Maybe.Just(a to SplitRemainder(m, next))) }, { FoldStep.Pure(m, Maybe.None()) })
}

internal fun <F, A> firstResult(v: LogicT<F, A>): K1<F, Maybe<A>> =
    v.run({ a, _ -> v.monad.pure(Maybe.Just(a)) }, { v.monad.pure(Maybe.None()) })

internal fun <A> collectPure(v: LogicT<Identity.T, A>, limit: Int? = null): List<A> = buildList {
    if (limit != null && limit <= 0) return@buildList
    val first = v.run<ObservationStep<Identity.T, A>?>({ a, next -> Identity(ObservationStep(a, next)) }, { Identity(null) })
    var step = Identity.narrow(first).value
    while (step != null) {
        add(step.value)
        if (size == limit) break
        step = Identity.narrow(step.next()).value
    }
}

internal fun <F, A> collectAll(v: LogicT<F, A>): K1<F, List<A>> {
    val m = v.monad
    if (m is MonadRec) return collectRec(v, m)
    if (m is IdentityMonad) return collectIdentity(v)
    val results = v.run<Chain<A>>({ a, next -> m.fmap({ it.prepend(a) }, next()) }, { m.pure(Chain.empty()) })
    return m.fmap(Chain<A>::toList, results)
}

internal fun <F, A> collectMany(n: Int, v: LogicT<F, A>): K1<F, List<A>> {
    val m = v.monad
    if (n <= 0) return m.pure(emptyList())
    if (m is MonadRec) return collectRec(v, m, n)
    if (m is IdentityMonad) return collectIdentity(v, n)
    return m.fmap(Chain<A>::toList, collectSteps(n, m, firstStep(v)))
}

private fun <F, A> firstStep(v: LogicT<F, A>): K1<F, ObservationStep<F, A>?> =
    v.run({ a, next -> v.monad.pure(ObservationStep(a, next)) }, { v.monad.pure(null) })

private fun <F, A> collectRec(v: LogicT<F, A>, m: MonadRec<F>, limit: Int? = null): K1<F, List<A>> =
    m.tailRecM(Observation(Chain.empty()) { firstStep(v) }) { (results, next) ->
        m.fmap({ step ->
            if (step == null) {
                Either.Right(results.toList())
            } else {
                val collected = results.append(step.value)
                if (collected.size == limit) Either.Right(collected.toList())
                else Either.Left(Observation(collected, step.next))
            }
        }, next())
    }

@Suppress("UNCHECKED_CAST")
private fun <F, A> collectIdentity(v: LogicT<F, A>, limit: Int? = null): K1<F, List<A>> =
    v.monad.pure(collectPure(v as LogicT<Identity.T, A>, limit))

private fun <F, A> collectSteps(n: Int, m: Monad<F>, steps: K1<F, ObservationStep<F, A>?>): K1<F, Chain<A>> =
    m.bind({ step ->
        when {
            step == null -> m.pure(Chain.empty())
            n == 1 -> m.pure(Chain.empty<A>().prepend(step.value))
            else -> m.fmap({ it.prepend(step.value) }, collectSteps(n - 1, m, step.next()))
        }
    }, steps)

private class SplitRemainder<F, A>(monad: Monad<F>, val next: Failure<F, Step<F, A>>) : LogicT<F, A>(monad) {
    override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> =
        monad.bind({ step ->
            when (step) {
                is Maybe.Just -> success(step.value.first) { step.value.second.run(success, failure) }
                is Maybe.None -> failure()
            }
        }, next().finish())
}

private class ObservationStep<F, A>(val value: A, val next: () -> K1<F, ObservationStep<F, A>?>)

private data class Observation<F, A>(val results: Chain<A>, val next: () -> K1<F, ObservationStep<F, A>?>)
