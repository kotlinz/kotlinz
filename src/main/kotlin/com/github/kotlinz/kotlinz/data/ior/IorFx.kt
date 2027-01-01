package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.ShortCircuitFx

internal class IorFx<L, R>(private val semigroup: SemigroupOf<L>) : ShortCircuitFx<K1<Ior.T, L>, Ior<L, R>>() {
  private val warnings = mutableListOf<L>()

  fun run(block: suspend MonadScope<K1<Ior.T, L>>.() -> R): Ior<L, R> {
    val result = runShortCircuit(block) { Ior.Right(it) }
    if (warnings.isEmpty()) return result
    val reduction = concatenationReduction(semigroup.reductionClass)
      ?: return warnings.foldRight(result) { warning, ior -> ior.prependLeft(semigroup, warning) }
    if (result is Ior.Left) {
      return Ior.Left(reduction.reduce { append ->
        warnings.forEach(append)
        append(result.value)
      })
    }
    val prefix = warnings.singleOrNull() ?: reduction.reduce(warnings::forEach)
    return result.prependLeft(semigroup, prefix)
  }

  override suspend fun <A> K1<K1<Ior.T, L>, A>.bind(): A = when (val ior = Ior.narrow(this)) {
    is Ior.Right -> ior.value
    is Ior.Both -> {
      if (!failed) warnings.add(ior.left)
      ior.right
    }
    is Ior.Left -> fail(Ior.Left(ior.value))
  }
}
