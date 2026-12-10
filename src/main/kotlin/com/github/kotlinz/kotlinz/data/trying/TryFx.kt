package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal fun <A> tryFx(block: suspend MonadScope<Try.T>.() -> A): Try<A> =
  TryFxCoroutine<A>().run(block)

private class TryFxCoroutine<A> : MonadScope<Try.T>, Continuation<A> {
  private var result: Result<A>? = null
  private var firstFailure: Throwable? = null
  private val shortCircuit = FailedTryBind()
  override val context = EmptyCoroutineContext

  fun run(block: suspend MonadScope<Try.T>.() -> A): Try<A> =
    try {
      Try.of {
        block.startCoroutine(this, this)
        checkNotNull(result).getOrThrow().also {
          if (firstFailure != null) throw shortCircuit
        }
      }
    } catch (signal: FailedTryBind) {
      if (signal !== shortCircuit) throw signal
      Try.Failure(checkNotNull(firstFailure))
    }

  override fun resumeWith(result: Result<A>) {
    this.result = result
  }

  override suspend fun <B> K1<Try.T, B>.bind(): B = when (val value = Try.narrow(this)) {
    is Try.Success -> value.value
    is Try.Failure -> {
      firstFailure = firstFailure ?: value.error
      throw shortCircuit
    }
  }
}

// Stay outside Try.of's Exception handling while the comprehension unwinds.
private class FailedTryBind : Throwable(null, null, false, false)
