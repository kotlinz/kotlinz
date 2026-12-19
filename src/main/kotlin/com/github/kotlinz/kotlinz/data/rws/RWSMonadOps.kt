package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Class-backed RWSMonadOps instance. */
interface RWSMonadOps<R, W: Monoid<*, W>, S> : RWSMonadOpsWithMonoid<R, W, S>, RWSMonad<R, W, S>

/** MonadOps (liftM family) for [RWS]. */
interface RWSMonadOpsWithMonoid<R, W, S>: MonadOps<K3<RWS.T, R, W, S>>, RWSMonadWithMonoid<R, W, S>
