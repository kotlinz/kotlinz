package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monadic lifting helpers for [ListK]. */
interface ListKMonadOps: MonadOps<ListK.T>, ListKMonad
