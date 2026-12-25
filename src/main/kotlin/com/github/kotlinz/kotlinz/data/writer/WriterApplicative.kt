package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid

/** Applicative instance for [Writer]; requires the Monoid class via [type]. */
interface WriterApplicative<W: Monoid<*, W>>: Applicative<K1<Writer.T, W>> {
  val type: Class<W>

  override fun <A> pure(v: A): Writer<W, A> = WriterInstance(MonoidOf.fromClass(type), type).pure(v)

  override fun <A, B> ap(f: K1<K1<Writer.T, W>, (A) -> B>, v: K1<K1<Writer.T, W>, A>): Writer<W, B> =
    WriterInstance(MonoidOf.fromClass(type), type).ap(f, v)
}
