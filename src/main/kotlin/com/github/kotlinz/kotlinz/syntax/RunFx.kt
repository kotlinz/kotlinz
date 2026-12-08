package com.github.kotlinz.kotlinz.syntax

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal fun <T, A> MonadScope<T>.runFx(block: suspend MonadScope<T>.() -> A): A {
  var result: Result<A>? = null
  block.startCoroutine(this, Continuation(EmptyCoroutineContext) { result = it })
  return checkNotNull(result).getOrThrow()
}
