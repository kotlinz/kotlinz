package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.syntax.FxCoroutine
import com.github.kotlinz.kotlinz.syntax.MonadScope

internal class IOFxScope<A>(
  monad: IOMonad,
  block: suspend MonadScope<IO.T>.() -> A
) : FxCoroutine<IO.T, A>(monad, block) {
  override suspend fun <B> K1<IO.T, B>.bind(): B =
    when (val result = bindValue(IO.narrow(this).attempt())) {
      is Either.Left -> throw result.value
      is Either.Right -> result.value
    }
}
