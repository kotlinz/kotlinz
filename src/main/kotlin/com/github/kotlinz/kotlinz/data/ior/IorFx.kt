package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx

internal class IorFx<L, R>(private val semigroup: SemigroupOf<L>) : MonadScope<K1<Ior.T, L>> {
  private val warnings = mutableListOf<L>()
  private var left: Ior.Left<L, R>? = null
  private val shortCircuit = ShortCircuit()

  fun run(block: suspend MonadScope<K1<Ior.T, L>>.() -> R): Ior<L, R> {
    val result = try {
      val value = runFx(block)
      left ?: Ior.Right<L, R>(value)
    } catch (signal: ShortCircuit) {
      if (signal !== shortCircuit) throw signal
      checkNotNull(left)
    }
    return warnings.foldRight(result) { warning, ior -> ior.prependLeft(semigroup, warning) }
  }

  override suspend fun <A> K1<K1<Ior.T, L>, A>.bind(): A = when (val ior = Ior.narrow(this)) {
    is Ior.Right -> ior.value
    is Ior.Both -> {
      if (left == null) warnings.add(ior.left)
      ior.right
    }
    is Ior.Left -> {
      left = left ?: Ior.Left(ior.value)
      throw shortCircuit
    }
  }

  private class ShortCircuit : RuntimeException(null, null, false, false)
}
