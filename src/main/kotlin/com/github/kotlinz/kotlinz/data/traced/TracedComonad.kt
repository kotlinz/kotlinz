package com.github.kotlinz.kotlinz.data.traced

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Comonad

/** Class-backed TracedComonad instance. */
interface TracedComonad<M: Monoid<*, M>> : TracedComonadWithMonoid<M>, TracedCopointed<M>, TracedFunctor<M>

/** Comonad instance for [Traced]. */
interface TracedComonadWithMonoid<M> : Comonad<K1<Traced.T, M>>, TracedCopointedWithMonoid<M>, TracedFunctorWithMonoid<M> {
  override fun <A> duplicate(v: K1<K1<Traced.T, M>, A>): Traced<M, K1<K1<Traced.T, M>, A>> {
    val traced = Traced.narrow(v)
    val offsets = offsetMonoid
    return Traced(offsets) { outer -> Traced(offsets) { inner -> traced.run(offsets.combine(outer, inner)) } }
  }

  override fun <A, B> extend(f: (K1<K1<Traced.T, M>, A>) -> B, v: K1<K1<Traced.T, M>, A>): Traced<M, B> {
    return Traced.narrow(fmap(f, duplicate(v)))
  }
}
