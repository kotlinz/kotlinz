package com.github.kotlinz.kotlinz.data.traced

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf

/** Traced operations with an explicit offset monoid. */
class TracedInstance<M>(override val offsetMonoid: MonoidOf<M>) : TracedComonadTracedWithMonoid<M>
