package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.group.Semigroup
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Derived monadic helpers (liftM..liftM3) for [Ior]. */
interface IorMonadOps<S: Semigroup<*, S>>: MonadOps<K1<Ior.T, S>>, IorMonad<S>
