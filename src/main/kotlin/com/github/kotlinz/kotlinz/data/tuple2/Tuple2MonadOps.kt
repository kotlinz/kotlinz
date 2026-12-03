package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monadic lifting helpers for [Tuple2]. */
interface Tuple2MonadOps<S: Monoid<*, S>>: MonadOps<K1<Tuple2.T, S>>, Tuple2Monad<S>
