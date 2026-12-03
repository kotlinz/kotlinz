package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal object IOFxScope : MonadScope<IO.T> {
  fun <A> run(block: suspend MonadScope<IO.T>.() -> A): A {
    var result: Result<A>? = null
    block.startCoroutine(this, Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result).getOrThrow()
  }

  override suspend fun <A> K1<IO.T, A>.bind(): A = IO.narrow(this).unsafeRun()
}
