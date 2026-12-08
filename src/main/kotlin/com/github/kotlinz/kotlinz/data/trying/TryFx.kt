package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal fun <A> tryFx(block: suspend MonadScope<Try.T>.() -> A): Try<A> =
  try {
    Try.of { TryFxCoroutine<A>().run(block) }
  } catch (failure: FailedTryBind) {
    Try.Failure(failure.error)
  }

private class TryFxCoroutine<A> : MonadScope<Try.T>, Continuation<A> {
  private var result: Result<A>? = null
  override val context = EmptyCoroutineContext

  fun run(block: suspend MonadScope<Try.T>.() -> A): A {
    block.startCoroutine(this, this)
    return checkNotNull(result).getOrThrow()
  }

  override fun resumeWith(result: Result<A>) {
    this.result = result
  }

  override suspend fun <B> K1<Try.T, B>.bind(): B = when (val value = Try.narrow(this)) {
    is Try.Success -> value.value
    is Try.Failure -> throw FailedTryBind(value.error)
  }
}

// Stay outside Try.of's Exception handling while the comprehension unwinds.
private class FailedTryBind(val error: Throwable) : Throwable(null, null, false, false)
