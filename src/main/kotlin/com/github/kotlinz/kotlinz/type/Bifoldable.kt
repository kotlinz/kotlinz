package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid

/**
 * A type constructor of two arguments whose values of both types can be folded into a summary,
 * such as `Either` or `Tuple2`.
 *
 * Laws:
 * - `bifoldMap` is consistent with `bifoldLeft`: `bifoldMap(m, f, g, v) == bifoldLeft(mzero, { acc, a -> acc op f(a) }, { acc, b -> acc op g(b) }, v)`
 * - Appending each value in `bifoldLeft` and prepending each value in `bifoldRight`
 *   reconstruct the same component order.
 *
 * @see Foldable
 * @see Bifunctor
 */
interface Bifoldable<T> {
  /** Left-associative fold, using `f` for first-argument values and `g` for second-argument values. */
  fun <A, B, C> bifoldLeft(initial: C, f: (C, A) -> C, g: (C, B) -> C, v: K2<T, A, B>): C
  /** Right-associative fold, using `f` for first-argument values and `g` for second-argument values. */
  fun <A, B, C> bifoldRight(initial: C, f: (A, C) -> C, g: (B, C) -> C, v: K2<T, A, B>): C

  /**
   * Maps every value to the monoid `M` with `f` or `g` and combines the results.
   * @param type the monoid class; it must have a no-arg constructor.
   */
  fun <A, B, M: Monoid<*, M>> bifoldMap(type: Class<M>, f: (A) -> M, g: (B) -> M, v: K2<T, A, B>): M =
    bifoldMap(MonoidOf.forReduction(type), f, g, v)

  /** Maps each side with [f] or [g] and combines the results in left-fold order using [monoid]. */
  fun <A, B, M> bifoldMap(monoid: MonoidOf<M>, f: (A) -> M, g: (B) -> M, v: K2<T, A, B>): M =
    bifoldLeft(monoid.empty, { acc, a -> monoid.combine(acc, f(a)) }, { acc, b -> monoid.combine(acc, g(b)) }, v)
}
