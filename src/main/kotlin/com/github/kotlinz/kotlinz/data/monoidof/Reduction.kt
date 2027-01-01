package com.github.kotlinz.kotlinz.data.monoidof

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid

internal fun interface Reduction<R> {
  fun reduce(visit: ((R) -> Unit) -> Unit): R
}

internal fun <R> MonoidOf<R>.reduceMapped(visit: ((R) -> Unit) -> Unit): R {
  val reduction = specializedReduction()
  if (reduction != null) return reduction.reduce(visit)
  var result = empty
  visit { result = combine(result, it) }
  return result
}

internal fun <R> MonoidOf<R>.specializedReduction(): Reduction<R>? =
  concatenationReduction() ?: collectionReduction(reductionClass)

internal fun <R> MonoidOf<R>.concatenationReduction(): Reduction<R>? =
  when (val type = reductionClass) {
    StringMonoid::class.java -> Reduction { visit ->
      type.cast(StringMonoid(buildString {
        visit { append((it as StringMonoid).value) }
      }))
    }
    ListMonoid::class.java -> Reduction { visit ->
      type.cast(ListMonoid(buildList<Any?> {
        visit { addAll((it as ListMonoid).value) }
      }))
    }
    else -> null
  }

internal fun <R> reduceCollection(type: Class<R>?, visit: ((R) -> Unit) -> Unit, fallback: () -> R): R {
  val reduction = collectionReduction(type) ?: return fallback()
  return reduction.reduce(visit)
}

private fun <R> collectionReduction(type: Class<R>?): Reduction<R>? =
  when (type) {
    SetMonoid::class.java -> Reduction { visit ->
      val elements = LinkedHashSet<Any?>()
      visit { elements.addAll((it as SetMonoid<*>).value) }
      type.cast(SetMonoid(elements))
    }
    MultisetMonoid::class.java -> Reduction { visit ->
      val counts = LinkedHashMap<Any?, Int>()
      visit { multiset ->
        (multiset as MultisetMonoid<*>).counts.forEach { (key, count) ->
          counts[key] = Math.addExact(counts[key] ?: 0, count)
        }
      }
      type.cast(MultisetMonoid(counts))
    }
    else -> null
  }
