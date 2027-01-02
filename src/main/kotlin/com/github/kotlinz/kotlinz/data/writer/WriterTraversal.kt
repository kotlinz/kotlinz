package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.type.applicative.Apply
import com.github.kotlinz.kotlinz.type.group.Monoid

@Suppress("UNCHECKED_CAST")
internal fun <G, A, B, R> Apply<G>.traverseWriter(
  f: (A) -> K1<G, B>,
  reverse: Boolean,
  build: ((A) -> B) -> R
): K1<G, R>? {
  val writer = when (this) {
    is WriterInstance<*> -> this
    is WriterApplicative<*> -> if (usesWriterDefaults()) instanceForTraversal(type) else return null
    else -> return null
  } as WriterInstance<Any?>
  val reduction = concatenationReduction(writer.logMonoid.reductionClass) ?: return null
  val logs = ArrayDeque<Any?>()
  val values = build { a ->
    val (value, log) = (f(a) as Writer<*, B>).run
    // Snapshot list contents before the next callback can mutate them.
    val snapshot = if (log is ListMonoid) ListMonoid(log.value.toList()) else log
    if (reverse) logs.addFirst(snapshot) else logs.addLast(snapshot)
    value
  }
  return writer.writer(values to reduction.reduce(logs::forEach)) as K1<G, R>
}

private fun <W: Monoid<*, W>> instanceForTraversal(type: Class<W>) = WriterInstance(MonoidOf.fromClass(type), type)

// Class-backed instances are open interfaces. Keep overrides on the ordinary applicative path.
private fun WriterApplicative<*>.usesWriterDefaults(): Boolean =
  javaClass.methods.all {
    // Kotlin also emits forwarding bridges for inherited interface methods.
    it.isBridge || when (it.name) {
      "pure", "ap" -> it.declaringClass == WriterApplicative::class.java
      "fmap" -> it.declaringClass == WriterFunctor::class.java
      else -> true
    }
  }
