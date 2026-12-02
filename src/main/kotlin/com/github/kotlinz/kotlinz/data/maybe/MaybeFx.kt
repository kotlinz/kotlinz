package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal class MaybeFx<A> : MonadScope<Maybe.T>, Continuation<A> {
  private lateinit var result: Maybe<A>
  private var shortCircuit: ShortCircuit? = null

  override val context = EmptyCoroutineContext

  fun run(block: suspend MonadScope<Maybe.T>.() -> A): Maybe<A> {
    block.startCoroutine(this, this)
    return result
  }

  override fun resumeWith(result: Result<A>) {
    val failure = result.exceptionOrNull()
    this.result = when {
      failure != null && failure !== shortCircuit -> throw failure
      shortCircuit != null -> Maybe.None()
      else -> Maybe.Just(result.getOrThrow())
    }
  }

  override suspend fun <B> K1<Maybe.T, B>.bind(): B = when (val maybe = Maybe.narrow(this)) {
    is Maybe.Just -> maybe.value
    is Maybe.None -> throw (shortCircuit ?: ShortCircuit().also { shortCircuit = it })
  }

  private class ShortCircuit : RuntimeException(null, null, false, false)
}
