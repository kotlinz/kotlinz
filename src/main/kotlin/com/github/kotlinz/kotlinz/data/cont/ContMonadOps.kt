package com.github.kotlinz.kotlinz.data.cont

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** MonadOps instance for [Cont]. */
interface ContMonadOps<R>: MonadOps<K1<Cont.T, R>>, ContMonad<R>
