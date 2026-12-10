package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.syntax.MonadScope

internal class ResourceFxScope(private val releases: ArrayDeque<IO<Unit>>) : MonadScope<Resource.T> {
  override suspend fun <A> K1<Resource.T, A>.bind(): A = Resource.narrow(this).acquire(releases)
}
