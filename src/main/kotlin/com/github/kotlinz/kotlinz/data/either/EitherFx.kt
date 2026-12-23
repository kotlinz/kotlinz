package com.github.kotlinz.kotlinz.data.either

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.ShortCircuitFx

internal class EitherFx<L, R> : ShortCircuitFx<K1<Either.T, L>, Either<L, R>>() {
  fun run(block: suspend MonadScope<K1<Either.T, L>>.() -> R): Either<L, R> =
    runShortCircuit(block) { Either.Right(it) }

  override suspend fun <A> K1<K1<Either.T, L>, A>.bind(): A = when (val either = Either.narrow(this)) {
    is Either.Right -> either.value
    is Either.Left -> fail(Either.Left(either.value))
  }
}
