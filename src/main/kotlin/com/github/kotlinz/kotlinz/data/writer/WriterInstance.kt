package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

internal class WriterInstance<W>(
  private val logMonoid: MonoidOf<W>,
  private val type: Class<W>? = null
) : MonadWriter<K1<Writer.T, W>, W> {
  override fun <A, B> fmap(f: (A) -> B, v: K1<K1<Writer.T, W>, A>): Writer<W, B> {
    val writer = Writer.narrow(v)
    val (value, w) = writer.run
    return Writer(logMonoid, type, Pair(f(value), w))
  }

  override fun <A> pure(v: A): Writer<W, A> = Writer(logMonoid, type, Pair(v, logMonoid.empty))

  override fun <A, B> ap(f: K1<K1<Writer.T, W>, (A) -> B>, v: K1<K1<Writer.T, W>, A>): Writer<W, B> {
    val writer = Writer.narrow(v)
    val writerf = Writer.narrow(f)
    val (value, w) = writerf.run
    val (value2, w2)= Writer.narrow(fmap(value, writer)).run
    return Writer(logMonoid, type, Pair(value2, logMonoid.combine(w, w2)))
  }

  override fun <A> join(v: K1<K1<Writer.T, W>, K1<K1<Writer.T, W>, A>>): Writer<W, A> {
    val writer = Writer.narrow(v)
    val (value, w) = writer.run
    val (value2, w2) = Writer.narrow(value).run
    return Writer(logMonoid, type, Pair(value2, logMonoid.combine(w, w2)))
  }

  override fun <A, B> bind(f: (A) -> K1<K1<Writer.T, W>, B>, v: K1<K1<Writer.T, W>, A>): Writer<W, B> {
    return Writer.narrow(super.bind(f, v))
  }

  override fun <A> writer(v: Pair<A, W>): Writer<W, A> = Writer(logMonoid, type, v)

  override fun <A> listen(v: K1<K1<Writer.T, W>, A>): Writer<W, Pair<A, W>> {
    val (a, w) = Writer.narrow(v).run
    return Writer(logMonoid, type, Pair(Pair(a, w), w))
  }

  override fun <A> pass(v: K1<K1<Writer.T, W>, Pair<A, (W) -> W>>): Writer<W, A> {
    val (pair, w) = Writer.narrow(v).run
    return Writer(logMonoid, type, Pair(pair.first, pair.second(w)))
  }

  override fun tell(w: W): Writer<W, Unit> = writer(Pair(Unit, w))
}
