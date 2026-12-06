package com.github.kotlinz.kotlinz.data.either

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal class EitherFx<L, R> : MonadScope<K1<Either.T, L>>, Continuation<R> {
  private lateinit var result: Either<L, R>
  private var left: Either.Left<L, R>? = null
  private val shortCircuit = ShortCircuit()

  override val context = EmptyCoroutineContext

  fun run(block: suspend MonadScope<K1<Either.T, L>>.() -> R): Either<L, R> {
    block.startCoroutine(this, this)
    return result
  }

  override fun resumeWith(result: Result<R>) {
    val failure = result.exceptionOrNull()
    if (failure != null && failure !== shortCircuit) throw failure
    this.result = left ?: Either.Right(result.getOrThrow())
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
