package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Applicative lifting helpers for [Tuple2]. */
interface Tuple2ApplicativeOps<S: Monoid<*, S>>: ApplicativeOps<K1<Tuple2.T, S>>, Tuple2Monad<S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Tuple2.T, S>, A>) -> Tuple2<S, B> {
    val lifted = super.liftA(f)
    return { a -> Tuple2.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Tuple2.T, S>, A>, K1<K1<Tuple2.T, S>, B>) -> Tuple2<S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Tuple2.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Tuple2.T, S>, A>, K1<K1<Tuple2.T, S>, B>, K1<K1<Tuple2.T, S>, C>) -> Tuple2<S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Tuple2.narrow(lifted(a, b, c)) }
  }
}
