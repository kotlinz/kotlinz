package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad

internal sealed interface FoldStep<F, R> {
    class Pure<F, R>(val monad: Monad<F>, val value: R) : FoldStep<F, R>
    class Done<F, R>(val result: K1<F, R>) : FoldStep<F, R>
    class More<F, R>(val next: () -> FoldStep<F, R>) : FoldStep<F, R>
}

internal typealias Failure<F, R> = () -> FoldStep<F, R>
internal typealias Success<F, A, R> = (A, Failure<F, R>) -> FoldStep<F, R>

// Keep backtracking inside the fold until a result or a base effect needs a concrete K1.
internal abstract class LogicTFold<F, A>(monad: Monad<F>) : LogicT<F, A>(monad) {
    abstract fun <R> fold(success: Success<F, A, R>, failure: Failure<F, R>): FoldStep<F, R>

    final override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> =
        fold({ a, next -> FoldStep.Done(success(a) { next().finish() }) }, { FoldStep.Done(failure()) }).finish()
}

internal fun <F, A, R> LogicT<F, A>.fold(success: Success<F, A, R>, failure: Failure<F, R>): FoldStep<F, R> =
    if (this is LogicTFold) fold(success, failure)
    else FoldStep.Done(run({ a, next -> success(a) { FoldStep.Done(next()) }.finish() }, { failure().finish() }))

internal tailrec fun <F, R> FoldStep<F, R>.finish(): K1<F, R> = when (this) {
    is FoldStep.Pure -> monad.pure(value)
    is FoldStep.Done -> result
    is FoldStep.More -> next().finish()
}
