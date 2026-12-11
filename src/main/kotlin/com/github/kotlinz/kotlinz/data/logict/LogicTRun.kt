package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.monad.Monad

internal typealias Step<F, A> = Maybe<Pair<A, LogicT<F, A>>>

internal fun <F, A> listSearch(monad: Monad<F>, values: List<A>): LogicT<F, A> {
    val snapshot = ArrayList(values)
    return object : LogicT<F, A>(monad) {
        override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> {
            fun step(index: Int): K1<F, R> =
                if (index == snapshot.size) failure() else success(snapshot[index]) { step(index + 1) }

            return step(0)
        }
    }
}

internal fun <F, A> deferLogic(monad: Monad<F>, f: () -> LogicT<F, A>): LogicT<F, A> = object : LogicT<F, A>(monad) {
    override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> =
        f().run(success, failure)
}

internal fun <F, A> splitStep(v: LogicT<F, A>): K1<F, Step<F, A>> {
    val m = v.monad
    return v.run({ a, next -> m.pure(Maybe.Just(Pair(a, reflect(m, next)))) }, { m.pure(Maybe.None()) })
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
    if (m is IdentityMonad) return collectIdentity(v)
    val results = v.run<Chain<A>>({ a, next -> m.fmap({ it.prepend(a) }, next()) }, { m.pure(Chain.empty()) })
    return m.fmap(Chain<A>::toList, results)
}

internal fun <F, A> collectMany(n: Int, v: LogicT<F, A>): K1<F, List<A>> {
    val m = v.monad
    if (n <= 0) return m.pure(emptyList())
    if (m is IdentityMonad) return collectIdentity(v, n)
    val first = v.run<ObservationStep<F, A>?>({ a, next -> m.pure(ObservationStep(a, next)) }, { m.pure(null) })
    return m.fmap(Chain<A>::toList, collectSteps(n, m, first))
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

private fun <F, A> reflect(m: Monad<F>, next: () -> K1<F, Step<F, A>>): LogicT<F, A> = object : LogicT<F, A>(m) {
    override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> =
        m.bind({ step: Step<F, A> -> fromStep(m, step).run(success, failure) }, next())
}

private fun <F, A> fromStep(m: Monad<F>, step: Step<F, A>): LogicT<F, A> = when (step) {
    is Maybe.Just -> LogicT.pure(m, step.value.first) orElse step.value.second
    is Maybe.None -> LogicT.empty(m)
}

private class ObservationStep<F, A>(val value: A, val next: () -> K1<F, ObservationStep<F, A>?>)
