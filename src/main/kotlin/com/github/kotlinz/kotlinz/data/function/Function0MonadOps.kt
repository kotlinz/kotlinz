package com.github.kotlinz.kotlinz.data.function

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Derived monadic helpers (liftM..liftM3) for [Function0]. */
interface Function0MonadOps: MonadOps<Function0.T>, Function0Monad
