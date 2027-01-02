package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.usesTraversalDefaults
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.type.Foldable
import com.github.kotlinz.kotlinz.type.applicative.Applicative

@Suppress("UNCHECKED_CAST")
internal fun <T, G, A, B> Foldable<T>.traverseConst(
  applicative: Applicative<G>,
  initial: K1<G, Chain<B>>,
  f: (A) -> K1<G, B>,
  v: K1<T, A>
): K1<G, Chain<B>>? {
  val type = when (applicative) {
    is ConstInstance<*> -> applicative.monoid.reductionClass
    is ConstApplicative<*> -> {
      if (!applicative.usesTraversalDefaults(ConstApplicative::class.java, ConstFunctor::class.java)) return null
      (initial as Const<*, *>).value?.javaClass
    }
    else -> return null
  }
  val reduction = concatenationReduction(type as Class<Any>?) ?: return null
  val summaries = foldr(ArrayDeque<Any>(), { a, suffix ->
    val value = (f(a) as Const<*, *>).value as Any
    // Snapshot list contents before the next callback can mutate them.
    suffix.addFirst(if (value is ListMonoid) ListMonoid(value.value.toList()) else value)
    suffix
  }, v)
  if (summaries.isEmpty()) return initial
  return Const<Any, Chain<B>>(reduction.reduce(summaries::forEach)) as K1<G, Chain<B>>
}
