package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.Monad

internal class Tuple2Instance<S>(private val monoid: MonoidOf<S>): Monad<K1<Tuple2.T, S>>, Tuple2Functor<S> {
  override fun <A> pure(v: A): Tuple2<S, A> = Tuple2(monoid.empty, v)

  override fun <A, B> ap(f: K1<K1<Tuple2.T, S>, (A) -> B>, v: K1<K1<Tuple2.T, S>, A>): Tuple2<S, B> {
    val tuplef = Tuple2.narrow(f)
    val tuple = Tuple2.narrow(v)
    return Tuple2(monoid.combine(tuplef.first, tuple.first), tuplef.second(tuple.second))
  }

  override fun <A> join(v: K1<K1<Tuple2.T, S>, K1<K1<Tuple2.T, S>, A>>): Tuple2<S, A> {
    val outer = Tuple2.narrow(v)
    val inner = Tuple2.narrow(outer.second)
    return Tuple2(monoid.combine(outer.first, inner.first), inner.second)
  }

  override fun <A, B> bind(f: (A) -> K1<K1<Tuple2.T, S>, B>, v: K1<K1<Tuple2.T, S>, A>): Tuple2<S, B> {
    return Tuple2.narrow(super.bind(f, v))
  }
}
