package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.syntax.MonadScope

internal class ResourceFxScope(private val releases: ArrayDeque<IO<Unit>>) : MonadScope<Resource.T> {
  override suspend fun <A> K1<Resource.T, A>.bind(): A {
    val checkpoint = releases.size
    return runCatching { Resource.narrow(this).acquire(releases) }.getOrElse { failure ->
      val acquired = List(releases.size - checkpoint) { releases.removeFirst() }
      releaseAll(acquired, failure)
      throw failure
    }
  }
}
