package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal class ResourceFxScope(private val releases: ArrayDeque<IO<Unit>>) : MonadScope<Resource.T> {
  fun <A> run(block: suspend MonadScope<Resource.T>.() -> A): A {
    var result: Result<A>? = null
    block.startCoroutine(this, Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result).getOrThrow()
  }

  override suspend fun <A> K1<Resource.T, A>.bind(): A = Resource.narrow(this).acquire(releases)
}
