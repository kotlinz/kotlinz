package com.github.kotlinz.kotlinz.data.reader

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** MonadOps (liftM family) for [Reader]. */
interface ReaderMonadOps<S>: MonadOps<K1<Reader.T, S>>, ReaderMonad<S>
