package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.group.Semigroup

/**
 * A [Foldable] that always contains at least one element, so it can be reduced without an initial
 * value and mapped into a [Semigroup] (no identity element needed).
 *
 * The default reductions use the first element visited by [foldl] or [foldr] as the accumulator.
 *
 * Laws:
 * - Non-emptiness: `toList(v).isNotEmpty()`
 * - `reduceLeft(f, v) == toList(v).reduce(f)` and `reduceRight(f, v) == toList(v).reduceRight(f)`
 * - `reduceMap` is consistent with `foldMap` for monoids: `reduceMap(m, f, v) == foldMap(m, f, v)`
 *
 * @see Foldable
 * @see Traversable1
 */
interface Foldable1<T>: Foldable<T> {
  /** Left-associative reduction: `f(f(a1, a2), a3)`. */
  @Suppress("UNCHECKED_CAST")
  fun <A> reduceLeft(f: (A, A) -> A, v: K1<T, A>): A =
    foldl<A, Any?>(Uninitialized, { acc, a ->
      if (acc === Uninitialized) a else f(acc as A, a)
    }, v) as A

  /** Right-associative reduction: `f(a1, f(a2, a3))`. */
  @Suppress("UNCHECKED_CAST")
  fun <A> reduceRight(f: (A, A) -> A, v: K1<T, A>): A =
    foldr<A, Any?>(Uninitialized, { a, acc ->
      if (acc === Uninitialized) a else f(a, acc as A)
    }, v) as A

  /**
   * Maps every element to the semigroup `S` and combines the results left to right.
   * Built-in strings and lists use a fresh builder. Sets and multisets accumulate in insertion order.
   * Other semigroups reuse one instance created at the first combine.
   * @param type the semigroup class; it must have a no-arg constructor.
   */
  fun <A, S: Semigroup<*, S>> reduceMap(type: Class<S>, f: (A) -> S, v: K1<T, A>): S =
    reduceMap(SemigroupOf.from(type), f, v)

  /** Maps every element before combining the results left to right using the supplied semigroup. */
  fun <A, R> reduceMap(semigroup: SemigroupOf<R>, f: (A) -> R, v: K1<T, A>): R {
    val mapped = toList(v).map(f)
    if (mapped.size == 1) return mapped.first()
    return when (val type = semigroup.reductionClass) {
      StringMonoid::class.java -> type.cast(StringMonoid(buildString {
        mapped.forEach { append((it as StringMonoid).value) }
      }))
      ListMonoid::class.java -> type.cast(ListMonoid(buildList<Any?> {
        mapped.forEach { addAll((it as ListMonoid).value) }
      }))
      SetMonoid::class.java -> {
        val elements = mapped.flatMapTo(LinkedHashSet<Any?>()) { (it as SetMonoid<*>).value }
        type.cast(SetMonoid(elements))
      }
      MultisetMonoid::class.java -> type.cast(mapped.sumMultisets())
      else -> mapped.reduce(semigroup.combine)
    }
  }

  /** Returns the first element. */
  fun <A> head(v: K1<T, A>): A = reduceLeft({ a, _ -> a }, v)
  /** Returns the last element. */
  fun <A> last(v: K1<T, A>): A = reduceLeft({ _, b -> b }, v)
}

private object Uninitialized

private fun List<*>.sumMultisets(): MultisetMonoid<Any?> {
  val counts = LinkedHashMap<Any?, Int>()
  forEach { multiset ->
    (multiset as MultisetMonoid<*>).counts.forEach { (key, count) ->
      counts[key] = Math.addExact(counts[key] ?: 0, count)
    }
  }
  return MultisetMonoid(counts)
}
