package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Class-backed RWSApplicative instance. */
interface RWSApplicative<R, W: Monoid<*, W>, S> : RWSApplicativeWithMonoid<R, W, S>, RWSFunctor<R, W, S>

/** Applicative instance for [RWS]. */
interface RWSApplicativeWithMonoid<R, W, S>: Applicative<K3<RWS.T, R, W, S>>, RWSFunctorWithMonoid<R, W, S> {
  override fun <A> pure(v: A): RWS<R, W, S, A> = RWS(logMonoid) { r, s -> Triple(v, s, logMonoid.empty) }

  override fun <A, B> ap(f: K1<K3<RWS.T, R, W, S>, (A) -> B>, v: K1<K3<RWS.T, R, W, S>, A>): RWS<R, W, S, B> {
    val argument = RWS.narrow(v)
    return chain(RWS.narrow(f), { argument }) { function, value -> function(value) }
  }
}

internal fun <R, W, S, A, B, C> RWSApplicativeWithMonoid<R, W, S>.chain(
  first: RWS<R, W, S, A>,
  next: (A) -> RWS<R, W, S, B>,
  result: (A, B) -> C
): RWS<R, W, S, C> {
  val logs = logMonoid
  return RWS(logs) { r, s ->
    val (a, s2, w1) = first.run(r, s)
    val (b, s3, w2) = next(a).run(r, s2)
    Triple(result(a, b), s3, logs.combine(w1, w2))
  }
}
