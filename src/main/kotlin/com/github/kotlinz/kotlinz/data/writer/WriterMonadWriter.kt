package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadWriter

/** MonadWriter instance for [Writer]. */
interface WriterMonadWriter<W: Monoid<*, W>>: MonadWriter<K1<Writer.T, W>, W>, WriterMonad<W> {
  override fun <A> writer(v: Pair<A, W>): Writer<W, A> =
    instance().writer(v)

  override fun <A> listen(v: K1<K1<Writer.T, W>, A>): Writer<W, Pair<A, W>> =
    instance().listen(v)

  override fun <A> pass(v: K1<K1<Writer.T, W>, Pair<A, (W) -> W>>): Writer<W, A> =
    instance().pass(v)

  override fun tell(w: W): Writer<W, Unit> = writer(Pair(Unit, w))

  private fun instance() = WriterInstance(MonoidOf.fromClass(type), type)
}
