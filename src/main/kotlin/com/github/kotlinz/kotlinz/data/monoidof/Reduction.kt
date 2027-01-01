package com.github.kotlinz.kotlinz.data.monoidof

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid

internal class Accumulator<R>(val append: (R) -> Unit, val finish: () -> R) {
  fun reduce(visit: ((R) -> Unit) -> Unit): R {
    visit(append)
    return finish()
  }
}

internal class Reduction<R>(val accumulator: () -> Accumulator<R>) {
  fun reduce(visit: ((R) -> Unit) -> Unit): R = accumulator().reduce(visit)
}

internal fun <R> MonoidOf<R>.reduceMapped(visit: ((R) -> Unit) -> Unit): R = accumulator().reduce(visit)

internal fun <R> MonoidOf<R>.accumulator(): Accumulator<R> {
  specializedReduction()?.let { return it.accumulator() }
  var result = empty
  return Accumulator({ result = combine(result, it) }) { result }
}

internal fun <R> MonoidOf<R>.specializedReduction(): Reduction<R>? = specializedReduction(reductionClass)

internal fun <R> specializedReduction(type: Class<R>?): Reduction<R>? =
  when (type) {
    StringMonoid::class.java -> Reduction {
      val text = StringBuilder()
      Accumulator({ text.append((it as StringMonoid).value) }) { type.cast(StringMonoid(text.toString())) }
    }
    ListMonoid::class.java -> Reduction {
      val elements = mutableListOf<Any?>()
      Accumulator({ elements.addAll((it as ListMonoid).value) }) {
        type.cast(ListMonoid(buildList<Any?>(elements.size) { addAll(elements) }))
      }
    }
    else -> collectionReduction(type)
  }

internal fun <R> reduceCollection(type: Class<R>?, visit: ((R) -> Unit) -> Unit, fallback: () -> R): R {
  val reduction = collectionReduction(type) ?: return fallback()
  return reduction.reduce(visit)
}

private fun <R> collectionReduction(type: Class<R>?): Reduction<R>? =
  when (type) {
    SetMonoid::class.java -> Reduction {
      val elements = LinkedHashSet<Any?>()
      Accumulator({ elements.addAll((it as SetMonoid<*>).value) }) { type.cast(SetMonoid(elements)) }
    }
    MultisetMonoid::class.java -> Reduction {
      val counts = LinkedHashMap<Any?, Int>()
      Accumulator({ multiset ->
        val additions = (multiset as MultisetMonoid<*>).counts
        // A caller can catch overflow and keep using the accumulator.
        if (additions.size > 1) {
          additions.forEach { (key, count) -> Math.addExact(counts[key] ?: 0, count) }
        }
        additions.forEach { (key, count) ->
          counts[key] = Math.addExact(counts[key] ?: 0, count)
        }
      }) { type.cast(MultisetMonoid(counts)) }
    }
    else -> null
  }
