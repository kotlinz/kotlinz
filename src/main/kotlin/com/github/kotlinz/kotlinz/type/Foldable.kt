package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid

/**
 * A data structure that can be reduced to a summary value by visiting its elements in order.
 *
 * Laws:
 * - `foldMap` is consistent with `foldl`: `foldMap(m, f, v) == foldl(mzero, { acc, a -> acc op f(a) }, v)`
 * - `toList(v) == foldr(emptyList(), ::cons, v)`
 *
 * @see Traversable
 * @see com.github.kotlinz.kotlinz.type.group.Monoid
 */
interface Foldable<T> {
  /** Left-associative fold: `f(f(f(initial, a1), a2), a3)`. */
  fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<T, A>): B
  /** Right-associative fold: `f(a1, f(a2, f(a3, initial)))`. */
  fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<T, A>): B

  /** Returns the first element in fold order, or [Maybe.None] if empty. The default visits every element. */
  fun <A> firstOrNone(v: K1<T, A>): Maybe<A> =
    foldl<A, Maybe<A>>(Maybe.None(), { first, a -> if (first is Maybe.None) Maybe.Just(a) else first }, v)

  /** Returns the first successful result in fold order. The default visits every element. */
  fun <A, B> firstMap(v: K1<T, A>, f: (A) -> Maybe<B>): Maybe<B> =
    foldl<A, Maybe<B>>(Maybe.None(), { first, a -> if (first is Maybe.None) f(a) else first }, v)

  /**
   * Maps every element to the monoid `M` and combines the results.
   * @param type the monoid class; it must have a no-arg constructor.
   */
  fun <A, M: Monoid<*, M>> foldMap(type: Class<M>, f: (A) -> M, v: K1<T, A>): M =
    foldMap(MonoidOf.forReduction(type), f, v)

  /** Maps every element and combines the results left to right, starting with [MonoidOf.empty]. */
  fun <A, R> foldMap(monoid: MonoidOf<R>, f: (A) -> R, v: K1<T, A>): R =
    monoid.reduceMapped { add -> foldl(Unit, { _, a -> add(f(a)) }, v) }

  /** Collects the elements into a list, preserving order. */
  fun <A> toList(v: K1<T, A>): List<A> = buildList {
    foldl(Unit, { _, a -> add(a) }, v)
  }

  /**
   * Counts the elements.
   * @throws ArithmeticException if the count exceeds [Int.MAX_VALUE].
   */
  fun <A> length(v: K1<T, A>): Int = foldl(0, { acc, _ -> Math.incrementExact(acc) }, v)

  /** Returns true when there are no elements. The default visits every element without counting. */
  fun <A> isEmpty(v: K1<T, A>): Boolean = foldl(true, { _, _ -> false }, v)
}

internal inline fun <R> MonoidOf<R>.reduceMapped(forEach: ((R) -> Unit) -> Unit): R =
  when (val type = reductionClass) {
    StringMonoid::class.java -> type.cast(StringMonoid(buildString {
      forEach { mapped -> append((mapped as StringMonoid).value) }
    }))
    ListMonoid::class.java -> type.cast(ListMonoid(buildList<Any?> {
      forEach { mapped -> addAll((mapped as ListMonoid).value) }
    }))
    SetMonoid::class.java -> {
      val elements = LinkedHashSet<Any?>()
      forEach { mapped -> elements.addAll((mapped as SetMonoid<*>).value) }
      type.cast(SetMonoid(elements))
    }
    MultisetMonoid::class.java -> {
      val counts = LinkedHashMap<Any?, Int>()
      forEach { mapped ->
        (mapped as MultisetMonoid<*>).counts.forEach { (key, count) ->
          counts[key] = Math.addExact(counts[key] ?: 0, count)
        }
      }
      type.cast(MultisetMonoid(counts))
    }
    else -> {
      var result = empty
      forEach { mapped -> result = combine(result, mapped) }
      result
    }
  }
