package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monadic lifting helpers for [Try]. */
interface TryMonadOps: MonadOps<Try.T>, TryMonad
