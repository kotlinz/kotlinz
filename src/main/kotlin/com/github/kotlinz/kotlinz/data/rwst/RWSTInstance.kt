package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Reader, writer, state and transformer operations for [RWST] with an explicit log dictionary. */
class RWSTInstance<F, R, W, S>(
    override val monad: Monad<F>,
    override val logMonoid: MonoidOf<W>
) : RWSTMonadReaderWithMonoid<F, R, W, S>,
    RWSTMonadWriterWithMonoid<F, R, W, S>,
    RWSTMonadStateWithMonoid<F, R, W, S>,
    RWSTMonadTransWithMonoid<F, R, W, S>
