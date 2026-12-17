package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx

internal class MaybeFx<A> : MonadScope<Maybe.T> {
  private var shortCircuit: ShortCircuit? = null

  fun run(block: suspend MonadScope<Maybe.T>.() -> A): Maybe<A> =
    try {
      val value = runFx(block)
      if (shortCircuit == null) Maybe.Just(value) else Maybe.None()
    } catch (signal: ShortCircuit) {
      if (signal !== shortCircuit) throw signal
      Maybe.None()
    }

  override suspend fun <B> K1<Maybe.T, B>.bind(): B = when (val maybe = Maybe.narrow(this)) {
    is Maybe.Just -> maybe.value
    is Maybe.None -> throw (shortCircuit ?: ShortCircuit().also { shortCircuit = it })
  }

  private class ShortCircuit : RuntimeException(null, null, false, false)
}
