package com.github.kotlinz.kotlinz.data.either

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx

internal class EitherFx<L, R> : MonadScope<K1<Either.T, L>> {
  private var left: Either.Left<L, R>? = null
  private val shortCircuit = ShortCircuit()

  fun run(block: suspend MonadScope<K1<Either.T, L>>.() -> R): Either<L, R> =
    try {
      val value = runFx(block)
      left ?: Either.Right(value)
    } catch (signal: ShortCircuit) {
      if (signal !== shortCircuit) throw signal
      checkNotNull(left)
    }

  override suspend fun <A> K1<K1<Either.T, L>, A>.bind(): A = when (val either = Either.narrow(this)) {
    is Either.Right -> either.value
    is Either.Left -> {
      left = left ?: Either.Left(either.value)
      throw shortCircuit
    }
  }

  private class ShortCircuit : RuntimeException(null, null, false, false)
}
