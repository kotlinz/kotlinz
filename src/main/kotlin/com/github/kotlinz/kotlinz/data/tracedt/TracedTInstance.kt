package com.github.kotlinz.kotlinz.data.tracedt

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.Comonad

/** TracedT operations with an explicit offset monoid. */
class TracedTInstance<M, W>(
    override val comonad: Comonad<W>,
    override val offsetMonoid: MonoidOf<M>
) : TracedTComonadTracedWithMonoid<M, W>, TracedTComonadTransWithMonoid<M, W>
