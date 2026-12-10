package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Monad instance for [Writer]; logs are combined left to right. */
interface WriterMonad<W: Monoid<*, W>>: Monad<K1<Writer.T, W>>, WriterApplicative<W>, WriterFunctor<W> {
  override fun <A> join(v: K1<K1<Writer.T, W>, K1<K1<Writer.T, W>, A>>): Writer<W, A> =
    WriterInstance(MonoidOf.fromClass(type), type).join(v)

  override fun <A, B> bind(f: (A) -> K1<K1<Writer.T, W>, B>, v: K1<K1<Writer.T, W>, A>): Writer<W, B> {
    return Writer.narrow(super.bind(f, v))
  }
}
