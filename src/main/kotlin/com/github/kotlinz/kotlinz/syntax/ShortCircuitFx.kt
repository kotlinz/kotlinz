package com.github.kotlinz.kotlinz.syntax

internal abstract class ShortCircuitFx<T, R : Any> : MonadScope<T> {
  private val signal = Signal()
  private var failure: R? = null

  protected val failed: Boolean get() = failure != null

  protected fun <A> runShortCircuit(block: suspend MonadScope<T>.() -> A, success: (A) -> R): R =
    try {
      val value = runFx(block)
      failure ?: success(value)
    } catch (caught: Signal) {
      if (caught !== signal) throw caught
      checkNotNull(failure)
    }

  protected fun fail(result: R): Nothing {
    failure = failure ?: result
    throw signal
  }

  private class Signal : RuntimeException(null, null, false, false)
}
