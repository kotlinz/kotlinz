package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monadic lifting helpers for [Maybe]. */
interface MaybeMonadOps: MonadOps<Maybe.T>, MaybeMonad
