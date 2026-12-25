package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine

internal open class FxCoroutine<T, A>(
  private val monad: Monad<T>,
  private val block: suspend MonadScope<T>.() -> A
) : MonadScope<T>, Continuation<A> {
  private var failure: K1<T, A>? = null
  private var signal: ShortCircuit? = null
  private lateinit var result: K1<T, A>

  override val context = EmptyCoroutineContext
  protected val failed: Boolean get() = failure != null

  fun run(): K1<T, A> {
    block.startCoroutine(this, this)
    return result
  }

  override fun resumeWith(result: Result<A>) {
    val error = result.exceptionOrNull()
    if (error != null && error !== signal) throw error
    this.result = failure ?: monad.pure(result.getOrThrow())
  }

  override suspend fun <B> K1<T, B>.bind(): B = bindValue(this)

  protected fun shortCircuit(value: K1<T, A>): Nothing {
    failure = failure ?: value
    throw (signal ?: ShortCircuit().also { signal = it })
  }

  protected suspend fun <B> bindValue(effect: K1<T, B>): B = suspendCoroutineUninterceptedOrReturn { continuation ->
    result = monad.bind({ value: B -> continuation.resume(value); result }, effect)
    COROUTINE_SUSPENDED
  }

  private class ShortCircuit : RuntimeException(null, null, false, false)
}
