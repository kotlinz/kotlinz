package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybet.MaybeT
import com.github.kotlinz.kotlinz.data.maybet.MaybeTMonadTrans
import com.github.kotlinz.kotlinz.type.monad.MonadError

// Expose transformer failures as values so the suspended block can unwind inside the base effect.
internal fun <T, E, A> MonadError<T, E>.transformerFx(block: suspend MonadScope<T>.() -> A): K1<T, A> =
  bind({ _: Unit ->
    object : FxCoroutine<T, A>(this, block) {
      override suspend fun <B> K1<T, B>.bind(): B =
        when (val either = bindValue(attempt(this))) {
          is Either.Right -> either.value
          is Either.Left -> shortCircuit(raiseError(either.value))
        }
    }.run()
  }, pure(Unit))

internal fun <F, A> MaybeTMonadTrans<F>.transformerFx(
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
