package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.specializedReduction
import com.github.kotlinz.kotlinz.type.Foldable
import com.github.kotlinz.kotlinz.type.applicative.Applicative

@Suppress("UNCHECKED_CAST")
internal fun <T, G, A, B> Foldable<T>.traverseWriter(
  applicative: Applicative<G>,
  initial: K1<G, Chain<B>>,
  f: (A) -> K1<G, B>,
  v: K1<T, A>
): K1<G, Chain<B>>? {
  if (!applicative.usesWriterDefaults()) return null
  val seed = initial as Writer<Any?, Chain<B>>
  val type = seed.logMonoid.reductionClass
  if (type != StringMonoid::class.java && type != ListMonoid::class.java) return null
  val reduction = seed.logMonoid.specializedReduction() ?: return null
  val logs = ArrayDeque<Any?>()
  val values = foldr(seed.run.first, { a, suffix ->
    val (value, log) = (f(a) as Writer<*, B>).run
    // Snapshot list contents before the next callback can mutate them.
    logs.addFirst(if (log is ListMonoid) ListMonoid(log.value.toList()) else log)
    suffix.prepend(value)
  }, v)
  return seed.mapRun { values to reduction.reduce(logs::forEach) } as K1<G, Chain<B>>
}

// Class-backed instances are open interfaces. Keep overrides on the ordinary applicative path.
private fun Applicative<*>.usesWriterDefaults(): Boolean = when (this) {
  is WriterInstance<*> -> true
  is WriterApplicative<*> -> javaClass.methods.all {
    // Kotlin also emits forwarding bridges for inherited interface methods.
    it.isBridge || when (it.name) {
      "pure", "ap" -> it.declaringClass == WriterApplicative::class.java
      "fmap" -> it.declaringClass == WriterFunctor::class.java
      else -> true
    }
  }
  else -> false
}
