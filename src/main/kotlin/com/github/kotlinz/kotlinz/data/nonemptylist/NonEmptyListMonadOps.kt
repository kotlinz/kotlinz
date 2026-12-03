package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** MonadOps (liftM family) for [NonEmptyList]. */
interface NonEmptyListMonadOps: MonadOps<NonEmptyList.T>, NonEmptyListMonad
