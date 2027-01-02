package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.type.Foldable
import com.github.kotlinz.kotlinz.type.applicative.Applicative

@Suppress("UNCHECKED_CAST")
internal fun <T, G, A, B> Foldable<T>.traverseIor(
  applicative: Applicative<G>,
  f: (A) -> K1<G, B>,
  v: K1<T, A>
): K1<G, Chain<B>>? {
  if (applicative !is IorApplicativeOf<*> || !applicative.usesIorDefaults()) return null
  val type = applicative.semigroup.reductionClass as Class<Any?>?
  val reduction = concatenationReduction(type) ?: return null
  val warnings = ArrayDeque<Any?>()
  val values = foldr<A, Chain<B>?>(Chain.empty(), { a, suffix ->
    when (val current = f(a) as Ior<*, B>) {
      is Ior.Left -> {
        warnings.clear()
        warnings.addFirst(current.value)
        null
      }
      is Ior.Right -> suffix?.prepend(current.value)
      is Ior.Both -> {
        warnings.prependWarning(current.left)
        suffix?.prepend(current.right)
      }
    }
  }, v)
  if (warnings.isEmpty()) return Ior.Right<Any?, Chain<B>>(checkNotNull(values)) as K1<G, Chain<B>>
  val warning = if (warnings.size == 1) warnings.first() else reduction.reduce(warnings::forEach)
  val result: Ior<Any?, Chain<B>> = if (values == null) Ior.Left(warning) else Ior.Both(warning, values)
  return result as K1<G, Chain<B>>
}

// A lone warning stays live until the first combination copies both operands.
private fun ArrayDeque<Any?>.prependWarning(warning: Any?) {
  if (size == 1) this[0] = first().snapshot()
  addFirst(if (isEmpty()) warning else warning.snapshot())
}

private fun Any?.snapshot(): Any? = if (this is ListMonoid) ListMonoid(value.toList()) else this

// Ignore Kotlin forwarding bridges, but keep overridden operations on the generic path.
private fun IorApplicativeOf<*>.usesIorDefaults(): Boolean = javaClass.methods.all {
  it.isBridge || when (it.name) {
    "pure", "ap", "prependLeft" -> it.declaringClass == IorApplicativeOf::class.java
    "fmap" -> it.declaringClass == IorFunctor::class.java
    else -> true
  }
}
