package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx

internal fun <A> tryFx(block: suspend MonadScope<Try.T>.() -> A): Try<A> =
  TryFxScope().run(block)

private class TryFxScope : MonadScope<Try.T> {
  private var firstFailure: Throwable? = null
  private val shortCircuit = FailedTryBind()

  fun <A> run(block: suspend MonadScope<Try.T>.() -> A): Try<A> =
    try {
      Try.of {
        runFx(block).also {
          if (firstFailure != null) throw shortCircuit
        }
      }
    } catch (signal: FailedTryBind) {
      if (signal !== shortCircuit) throw signal
      Try.Failure(checkNotNull(firstFailure))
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
