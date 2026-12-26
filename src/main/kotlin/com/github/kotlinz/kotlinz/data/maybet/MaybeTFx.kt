package com.github.kotlinz.kotlinz.data.maybet

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.syntax.FxCoroutine
import com.github.kotlinz.kotlinz.syntax.MonadScope

internal fun <F, A> MaybeTMonadTrans<F>.maybeTFx(
  block: suspend MonadScope<K1<MaybeT.T, F>>.() -> A
): MaybeT<F, A> =
  bind({ _: Unit ->
    object : FxCoroutine<K1<MaybeT.T, F>, A>(this, block) {
      override suspend fun <B> K1<K1<MaybeT.T, F>, B>.bind(): B =
        when (val maybe = bindValue(lift(MaybeT.narrow(this).run))) {
          is Maybe.Just -> maybe.value
          is Maybe.None -> shortCircuit(MaybeT.none(monad))
        }
    }.run()
  }, pure(Unit))
