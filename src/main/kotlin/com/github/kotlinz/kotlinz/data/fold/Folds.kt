package com.github.kotlinz.kotlinz.data.fold

import com.github.kotlinz.kotlinz.data.maybe.Maybe

/** Sums the inputs. */
fun Fold.Companion.sum(): Fold<Int, Int> = of(0, { s, a: Int -> s + a }) { it }

/** Multiplies the inputs. */
fun Fold.Companion.product(): Fold<Int, Int> = of(1, { s, a: Int -> s * a }) { it }

/**
 * Counts the inputs.
 * @throws ArithmeticException if the count exceeds [Int.MAX_VALUE].
 */
fun <A> Fold.Companion.length(): Fold<A, Int> = of(0, { s, _: A -> Math.incrementExact(s) }) { it }

/** Returns the largest input, or `None` when there are no inputs. */
fun <A: Comparable<A>> Fold.Companion.maximum(): Fold<A, Maybe<A>> = best { a, b -> a >= b }

/** Returns the smallest input, or `None` when there are no inputs. */
fun <A: Comparable<A>> Fold.Companion.minimum(): Fold<A, Maybe<A>> = best { a, b -> a <= b }

/** Collects the inputs into a list, preserving their order. */
fun <A> Fold.Companion.list(): Fold<A, List<A>> =
  withInitializer({ ArrayList<A>() }, { items, a -> items.apply { add(a) } }) { Prefix(it) }

/** Returns whether any input satisfies [p]. */
fun <A> Fold.Companion.any(p: (A) -> Boolean): Fold<A, Boolean> = of(false, { s, a: A -> s || p(a) }) { it }

/** Returns whether every input satisfies [p]. */
fun <A> Fold.Companion.all(p: (A) -> Boolean): Fold<A, Boolean> = of(true, { s, a: A -> s && p(a) }) { it }

private fun <A> Fold.Companion.best(keep: (A, A) -> Boolean): Fold<A, Maybe<A>> =
  of<Maybe<A>, A, Maybe<A>>(Maybe.None(), { s, a -> if (s is Maybe.Just && keep(s.value, a)) s else Maybe.Just(a) }) { it }

// Each scan shares an append-only buffer, but each prefix keeps its original bounds.
private class Prefix<A>(private val items: List<A>) : AbstractList<A>(), RandomAccess {
  override val size = items.size

  override fun get(index: Int): A {
    if (index !in indices) throw IndexOutOfBoundsException("Index: $index, size: $size")
    return items[index]
  }
}
