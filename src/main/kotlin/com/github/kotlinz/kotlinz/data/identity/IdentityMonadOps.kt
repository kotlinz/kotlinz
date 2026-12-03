package com.github.kotlinz.kotlinz.data.identity

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Derived monadic helpers (liftM..liftM3) for [Identity]. */
interface IdentityMonadOps: MonadOps<Identity.T>, IdentityMonad
