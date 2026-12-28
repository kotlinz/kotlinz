package com.github.kotlinz.kotlinz.data.iort

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.syntax.FxCoroutine
import com.github.kotlinz.kotlinz.syntax.MonadScope

// Run the base effect once, then accumulate its warning only if the block has not failed.
internal fun <F, E, A> IorTMonadErrorOf<F, E>.iorTFx(
  block: suspend MonadScope<K2<IorT.T, F, E>>.() -> A
): IorT<F, E, A> =
  bind({ _: Unit ->
    object : FxCoroutine<K2<IorT.T, F, E>, A>(this, block) {
      override suspend fun <B> K1<K2<IorT.T, F, E>, B>.bind(): B =
        when (val ior = bindValue(IorT.lift(monad, semigroup, IorT.narrow(this).run))) {
          is Ior.Left -> shortCircuit(raiseError(ior.value))
          is Ior.Right -> ior.value
          is Ior.Both -> if (failed) ior.right else bindValue(IorT.both(monad, semigroup, ior.left, ior.right))
        }
    }.run()
  }, pure(Unit))
