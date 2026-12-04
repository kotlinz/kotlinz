package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.data.io.IO

internal fun releaseAll(releases: ArrayDeque<IO<Unit>>, primary: Throwable? = null): Throwable? =
  releases.fold(primary) { failure, release ->
    val released = runCatching { release.unsafeRun() }.exceptionOrNull()
    if (failure == null) released
    else failure.apply { if (released != null && released !== this) addSuppressed(released) }
  }
