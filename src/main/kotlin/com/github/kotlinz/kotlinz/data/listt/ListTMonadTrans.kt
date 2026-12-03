package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.monad.MonadTrans

/** MonadTrans instance for [ListT], preserving the branches of the base monad. */
interface ListTMonadTrans<F> : MonadTrans<F, K1<ListT.T, F>>, ListTMonad<F> {
    /**
     * Lifts [v] to yield one element per successful base branch.
     * [ListT.toList] preserves those branches, collecting a singleton list in each one.
     * Collecting lifted `listKOf(1, 2)` gives a `ListK` with value `[[1], [2]]`, and collecting
     * lifted `Identity(1)` gives `Identity([1])`.
     */
    override fun <A> lift(v: K1<F, A>): ListT<F, A> = ListT(monad) {
        monad.fmap({ a: A -> Maybe.Just(Pair(a, ListT.empty<F, A>(monad))) }, v)
    }
}
