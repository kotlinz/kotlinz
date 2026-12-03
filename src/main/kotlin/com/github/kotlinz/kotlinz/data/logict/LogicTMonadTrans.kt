package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadTrans

/** MonadTrans instance for [LogicT], preserving the branches of the base monad. */
interface LogicTMonadTrans<F> : MonadTrans<F, K1<LogicT.T, F>>, LogicTMonad<F> {
    /**
     * Lifts [v] to yield one result per successful base branch.
     * [LogicT.observeAllT] preserves those branches, collecting a singleton list in each one.
     * Collecting lifted `listKOf(1, 2)` gives a `ListK` with value `[[1], [2]]`, and collecting
     * lifted `Identity(1)` gives `Identity([1])`.
     */
    override fun <A> lift(v: K1<F, A>): LogicT<F, A> = object : LogicT<F, A>(monad) {
        override fun <R> run(success: (A, () -> K1<F, R>) -> K1<F, R>, failure: () -> K1<F, R>): K1<F, R> =
            monad.bind({ a -> success(a, failure) }, v)
    }
}
