package com.github.kotlinz.kotlinz.data.traced

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.pointed.Copointed

/** Class-backed TracedCopointed instance. */
interface TracedCopointed<M: Monoid<*, M>> : TracedCopointedWithMonoid<M> {
  val type: Class<M>
  override val offsetMonoid: MonoidOf<M> get() = MonoidOf.fromClass(type)
}

/** Copointed instance for [Traced]. */
interface TracedCopointedWithMonoid<M> : Copointed<K1<Traced.T, M>> {
  val offsetMonoid: MonoidOf<M>

  override fun <A> extract(v: K1<K1<Traced.T, M>, A>): A = Traced.narrow(v).run(offsetMonoid.empty)
}
