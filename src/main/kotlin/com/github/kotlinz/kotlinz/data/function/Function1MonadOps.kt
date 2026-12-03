package com.github.kotlinz.kotlinz.data.function

import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Derived monadic helpers (liftM..liftM3) for [Function1]. */
interface Function1MonadOps<R>: MonadOps<K2<Function1.T, Unit, R>>, Function1Monad<R>
