package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf

/** All [RWS] operations for a log type with an explicit monoid dictionary. */
class RWSInstance<R, W, S>(override val logMonoid: MonoidOf<W>) :
  RWSMonadReaderWithMonoid<R, W, S>,
  RWSMonadWriterWithMonoid<R, W, S>,
  RWSMonadStateWithMonoid<R, W, S>,
  RWSApplicativeOpsWithMonoid<R, W, S>,
  RWSMonadOpsWithMonoid<R, W, S>
