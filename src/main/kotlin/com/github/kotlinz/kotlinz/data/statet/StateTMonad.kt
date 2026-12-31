package com.github.kotlinz.kotlinz.data.statet

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.sequenceState
import com.github.kotlinz.kotlinz.type.monad.Monad

/**
 * Monad instance for [StateT].
 *
 * Each bound transition calls the preceding transition directly before invoking the base monad's
 * `bind`. Running a deeply left-nested chain can overflow the stack even with a stack-safe base.
 */
interface StateTMonad<F, S> : Monad<K2<StateT.T, F, S>>, StateTApplicative<F, S>, StateTFunctor<F, S> {
    override fun <A> join(v: K1<K2<StateT.T, F, S>, K1<K2<StateT.T, F, S>, A>>): StateT<F, S, A> = bind({ it }, v)

    override fun <A, B> bind(f: (A) -> K1<K2<StateT.T, F, S>, B>, v: K1<K2<StateT.T, F, S>, A>): StateT<F, S, B> =
        StateT(monad, monad.sequenceState(StateT.narrow(v).run) { a -> StateT.narrow(f(a)).run })
}
