package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fx
import com.github.kotlinz.kotlinz.syntax.runFx

internal fun <W, A> writerFx(
  logMonoid: MonoidOf<W>,
  type: Class<W>?,
  block: suspend MonadScope<K1<Writer.T, W>>.() -> A
): Writer<W, A> {
  val reduction = logMonoid.concatenationReduction()
    ?: return Writer.narrow(WriterInstance(logMonoid, type).fx(block))
  var result: Result<A>? = null
  val log = reduction.reduce { append ->
    result = Result.success(WriterFxScope(append).runFx(block))
  }
  return Writer(logMonoid, type, Pair(checkNotNull(result).getOrThrow(), log))
}

private class WriterFxScope<W>(private val append: (W) -> Unit) : MonadScope<K1<Writer.T, W>> {
  override suspend fun <A> K1<K1<Writer.T, W>, A>.bind(): A {
    val (value, log) = Writer.narrow(this).run
    append(log)
    return value
  }
}
