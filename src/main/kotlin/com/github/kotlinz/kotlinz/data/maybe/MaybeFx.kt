package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.ShortCircuitFx

internal class MaybeFx<A> : ShortCircuitFx<Maybe.T, Maybe<A>>() {
  fun run(block: suspend MonadScope<Maybe.T>.() -> A): Maybe<A> =
    runShortCircuit(block) { Maybe.Just(it) }

  override suspend fun <B> K1<Maybe.T, B>.bind(): B = when (val maybe = Maybe.narrow(this)) {
    is Maybe.Just -> maybe.value
    is Maybe.None -> fail(Maybe.None())
  }
}
