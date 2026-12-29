package com.github.kotlinz.kotlinz.data.monoidof

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid

internal fun <R> MonoidOf<R>.reduceMapped(visit: ((R) -> Unit) -> Unit): R =
  when (val type = reductionClass) {
    StringMonoid::class.java -> type.cast(StringMonoid(buildString {
      visit { append((it as StringMonoid).value) }
    }))
    ListMonoid::class.java -> type.cast(ListMonoid(buildList<Any?> {
      visit { addAll((it as ListMonoid).value) }
    }))
    else -> reduceCollection(type, visit) {
      var result = empty
      visit { result = combine(result, it) }
      result
    }
  }

internal fun <R> reduceCollection(type: Class<R>?, visit: ((R) -> Unit) -> Unit, fallback: () -> R): R =
  when (type) {
    SetMonoid::class.java -> {
      val elements = LinkedHashSet<Any?>()
      visit { elements.addAll((it as SetMonoid<*>).value) }
      type.cast(SetMonoid(elements))
    }
    MultisetMonoid::class.java -> {
      val counts = LinkedHashMap<Any?, Int>()
      visit { multiset ->
        (multiset as MultisetMonoid<*>).counts.forEach { (key, count) ->
          counts[key] = Math.addExact(counts[key] ?: 0, count)
        }
      }
      type.cast(MultisetMonoid(counts))
    }
    else -> fallback()
  }
