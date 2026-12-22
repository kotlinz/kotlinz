package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.Functor
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Class-backed RWSFunctor instance. */
interface RWSFunctor<R, W: Monoid<*, W>, S> : RWSFunctorWithMonoid<R, W, S> {
  val type: Class<W>
  override val logMonoid: MonoidOf<W> get() = MonoidOf.fromClass(type)
}

/** Functor instance for [RWS]. */
interface RWSFunctorWithMonoid<R, W, S>: Functor<K3<RWS.T, R, W, S>> {
  /** Supplies the identity and combination operation for the log. */
  val logMonoid: MonoidOf<W>

  override fun <A, B> fmap(f: (A) -> B, v: K1<K3<RWS.T, R, W, S>, A>): RWS<R, W, S, B> {
    val rws = RWS.narrow(v)
    return RWS(rws.logMonoid) { r, s ->
      val (value, s2, w) = rws.run(r, s)
      Triple(f(value), s2, w)
    }
  }
}
