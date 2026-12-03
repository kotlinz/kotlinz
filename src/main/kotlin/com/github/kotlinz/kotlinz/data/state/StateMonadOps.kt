package com.github.kotlinz.kotlinz.data.state

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monadic lifting helpers for [State]. */
interface StateMonadOps<S>: MonadOps<K1<State.T, S>>, StateMonad<S>
