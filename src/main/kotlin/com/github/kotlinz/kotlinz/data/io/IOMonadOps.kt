package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Derived monadic helpers (liftM..liftM3) for [IO]. */
interface IOMonadOps: MonadOps<IO.T>, IOMonad
