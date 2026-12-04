package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Applicative lifting helpers for [Writer]. */
interface WriterApplicativeOps<W: Monoid<*, W>>: ApplicativeOps<K1<Writer.T, W>>, WriterMonad<W> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Writer.T, W>, A>) -> Writer<W, B> {
    val lifted = super.liftA(f)
    return { a -> Writer.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Writer.T, W>, A>, K1<K1<Writer.T, W>, B>) -> Writer<W, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Writer.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Writer.T, W>, A>, K1<K1<Writer.T, W>, B>, K1<K1<Writer.T, W>, C>) -> Writer<W, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Writer.narrow(lifted(a, b, c)) }
  }
}
