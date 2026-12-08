package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope

internal object IOFxScope : MonadScope<IO.T> {
  override suspend fun <A> K1<IO.T, A>.bind(): A = IO.narrow(this).unsafeRun()
}
