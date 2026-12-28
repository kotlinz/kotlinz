package com.github.kotlinz.kotlinz.data.zipper

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.applicative.Apply
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.group.Semigroup

/**
 * A non-empty list with a cursor: the [focus] element plus the elements to its left and right.
 *
 * [lefts] and [rights] are both exposed in list order, so [toList] is `lefts + focus + rights`.
 * The side lists are read-only snapshots. Adjacent positions share storage.
 * Moving after a focus edit updates only a logarithmic path in the backing tree.
 * The first move from a zipper constructed with separate sides may combine them once.
 * Moving the cursor with [left] / [right] returns [Maybe.None] at the ends. As a comonad,
 * [duplicate] yields the zipper focused at every position, which makes [extend] a natural fit for
 * context-dependent transformations such as moving averages or cellular automata.
 *
 * Instances: Functor, Foldable, Foldable1, Traversable, Traversable1, Copointed, Comonad.
 *
 * ```kotlin
 * val z = ListZipper.of(1, 2, 3)                 // focus on 1
 * z.right() fmap { it.modify { x -> x * 10 } }   // Just(ListZipper([1], 20, [3]))
 * z.extend { w -> ListZipper.narrow(w).toList().sum() } // every position sees the whole list
 * ```
 */
class ListZipper<A>(lefts: List<A>, val focus: A, rights: List<A>): K1<ListZipper.T, A> {
  private val leftSlice = snapshotSide(lefts)
  private val rightSlice = snapshotSide(rights)
  val lefts: List<A> get() = leftSlice
  val rights: List<A> get() = rightSlice

  operator fun component1(): List<A> = lefts
  operator fun component2(): A = focus
  operator fun component3(): List<A> = rights

  /** Creates a zipper with the supplied replacements. */
  fun copy(lefts: List<A> = this.lefts, focus: A = this.focus, rights: List<A> = this.rights): ListZipper<A> =
    ListZipper(lefts, focus, rights)

  override fun equals(other: Any?): Boolean =
    this === other || (other is ListZipper<*> && lefts == other.lefts && focus == other.focus && rights == other.rights)

  override fun hashCode(): Int = 31 * (31 * lefts.hashCode() + (focus?.hashCode() ?: 0)) + rights.hashCode()

  override fun toString(): String = "ListZipper(lefts=$lefts, focus=$focus, rights=$rights)"

  /** Witness type used to encode `ListZipper` as a higher-kinded `K1<ListZipper.T, A>`. */
  class T

  companion object {
    /** Downcasts a higher-kinded value back to [ListZipper]. */
    fun <A> narrow(v: K1<T, A>): ListZipper<A> = v as ListZipper<A>

    /** A zipper focused on [head], with [tail] to its right. */
    fun <A> of(head: A, vararg tail: A): ListZipper<A> = ListZipper(listOf(), head, tail.asList())
    /** A zipper focused on the first element of [list], or `null` when it is empty. */
    fun <A> fromList(list: List<A>): ListZipper<A>? {
      val elements = ZipperElements.from(list)
      return if (elements.size == 0) null else focusedAt(0, elements)
    }
    /** A zipper focused on the head of [list]. */
    fun <A> fromNonEmptyList(list: NonEmptyList<A>): ListZipper<A> = ListZipper(listOf(), list.head, list.tail)

    internal fun <A> fromList(list: List<A>, index: Int): ListZipper<A> = focusedAt(index, ZipperElements.from(list))

    private val comonad = object: ListZipperComonad {}
    private val traversable = object: ListZipperTraversable1 {}
  }

  /** The position of the focus, counting from 0. */
  val index: Int get() = lefts.size
  /** The number of elements. */
  val size: Int get() = lefts.size + 1 + rights.size
  /** Moves the focus one step left, or returns [Maybe.None] at the first element. */
  fun left(): Maybe<ListZipper<A>> =
    if (lefts.isEmpty()) Maybe.None() else Maybe.Just(moveTo(index - 1))
  /** Moves the focus one step right, or returns [Maybe.None] at the last element. */
  fun right(): Maybe<ListZipper<A>> =
    if (rights.isEmpty()) Maybe.None() else Maybe.Just(moveTo(index + 1))
  /** Moves the focus to the first element. */
  fun start(): ListZipper<A> = moveTo(0)
  /** Moves the focus to the last element. */
  fun end(): ListZipper<A> = moveTo(size - 1)
  /** Moves the focus to [position], clamped to the valid range. */
  fun moveTo(position: Int): ListZipper<A> {
    val target = position.coerceIn(0, size - 1)
    val elements = updatedElements() ?: ZipperElements.from(toList())
    return focusedAt(target, elements)
  }
  /** Replaces the focus with `f(focus)`. */
  fun modify(f: (A) -> A): ListZipper<A> = copy(focus = f(focus))
  /** Replaces the focus with [value]. */
  fun set(value: A): ListZipper<A> = copy(focus = value)
  /** Collects all elements in list order in linear time. */
  fun toList(): List<A> =
    foldl(ArrayList<A>(size)) { result, value -> result.apply { add(value) } }
  /** Collects all elements in list order as a [NonEmptyList] in linear time. */
  fun toNonEmptyList(): NonEmptyList<A> {
    val values = toList()
    return NonEmptyList(values.first(), values.subList(1, values.size))
  }

  // Functor
  /** Applies [f] in list order in linear time, keeping the focus position. */
  infix fun <B> fmap(f: (A) -> B): ListZipper<B> =
    ListZipper(leftSlice.mapRange(f), f(focus), rightSlice.mapRange(f))

  // Comonad
  /** Returns the [focus]. */
  fun extract(): A = comonad.extract(this)
  /** The zipper focused at every position, with this zipper as the focus. */
  fun duplicate(): ListZipper<K1<T, A>> = comonad.duplicate(this)
  /** Applies [f] to the zipper focused at every position. */
  fun <B> extend(f: (K1<T, A>) -> B): ListZipper<B> = comonad.extend(f, this)

  // Foldable / Foldable1
  internal fun <B> firstMap(f: (A) -> Maybe<B>): Maybe<B> {
    val match = { value: A -> f(value) as? Maybe.Just }
    return leftSlice.firstNotNullOfOrNull(match) ?: match(focus) ?: rightSlice.firstNotNullOfOrNull(match) ?: Maybe.None()
  }

  /** Folds all elements from the left. */
  fun <B> foldl(initial: B, f: (B, A) -> B): B {
    val left = leftSlice.fold(initial, reversed = false, f)
    return rightSlice.fold(f(left, focus), reversed = false, f)
  }
  /** Folds all elements from the right. */
  fun <B> foldr(initial: B, f: (A, B) -> B): B {
    val step = { acc: B, value: A -> f(value, acc) }
    val right = rightSlice.fold(initial, reversed = true, step)
    return leftSlice.fold(f(focus, right), reversed = true, step)
  }
  /** Maps every element into the Monoid [M] and combines the results. */
  fun <M: Monoid<*, M>> foldMap(type: Class<M>, f: (A) -> M): M = traversable.foldMap(type, f, this)

  fun <B> foldMap(monoid: MonoidOf<B>, f: (A) -> B): B = traversable.foldMap(monoid, f, this)
  /** Reduces all elements left to right without an initial value. */
  fun reduceLeft(f: (A, A) -> A): A = traversable.reduceLeft(f, this)
  /** Maps every element into the Semigroup [type] and combines the results. */
  fun <S: Semigroup<*, S>> reduceMap(type: Class<S>, f: (A) -> S): S = traversable.reduceMap(type, f, this)

  fun <R> reduceMap(semigroup: SemigroupOf<R>, f: (A) -> R): R = traversable.reduceMap(semigroup, f, this)

  // Traversable / Traversable1
  /**
   * Invokes [f] on each element from right to left while building the combined effect.
   * With IO, the returned effects run from left to right when the combined IO runs.
   * The resulting zipper preserves the original focus index.
   */
  fun <G, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>): K1<G, K1<T, B>> = traversable.traverse(applicative, f, this)
  /**
   * Invokes [f] on each element from right to left while building the combined effect.
   * With IO, the returned effects run from left to right when the combined IO runs.
   * The resulting zipper preserves the original focus index.
   * A non-empty zipper can be traversed using just an [Apply].
   */
  fun <G, B> traverse1(apply: Apply<G>, f: (A) -> K1<G, B>): K1<G, K1<T, B>> = traversable.traverse1(apply, f, this)

  internal fun updatedElements(): ZipperElements<A>? {
    val elements = leftSlice.elements
    if (rightSlice.elements !== elements || leftSlice.offset != 0 ||
      rightSlice.offset != index + 1 || rightSlice.size != elements.size - rightSlice.offset
    ) return null
    return elements.updated(index, focus)
  }
}

/** Creates a [ListZipper] focused on the head of this [NonEmptyList]. */
fun <A> NonEmptyList<A>.toListZipper(): ListZipper<A> = ListZipper.fromNonEmptyList(this)

private fun <A> snapshotSide(side: List<A>): ZipperSlice<A> =
  if (side is ZipperSlice) side else ZipperElements.from(side).let { ZipperSlice(it, 0, it.size) }

private fun <A> focusedAt(index: Int, elements: ZipperElements<A>): ListZipper<A> =
  ListZipper(
    ZipperSlice(elements, 0, index),
    elements[index],
    ZipperSlice(elements, index + 1, elements.size - index - 1)
  )

private class ZipperSlice<A>(
  val elements: ZipperElements<A>,
  val offset: Int,
  override val size: Int
) : AbstractList<A>(), RandomAccess {
  fun <B : Any> firstNotNullOfOrNull(f: (A) -> B?): B? =
    elements.firstNotNullOfOrNull(offset, offset + size, f)

  fun <B> fold(initial: B, reversed: Boolean, f: (B, A) -> B): B =
    elements.fold(offset, offset + size, initial, reversed, f)

  fun <B> mapRange(f: (A) -> B): List<B> =
    fold(ArrayList<B>(size), reversed = false) { result, value -> result.apply { add(f(value)) } }

  override fun hashCode(): Int =
    fold(1, reversed = false) { hash, value -> 31 * hash + value.hashCode() }

  override fun iterator(): Iterator<A> = elements.iterator(offset, offset + size)

  override fun get(index: Int): A {
    if (index !in indices) throw IndexOutOfBoundsException("Index: $index, size: $size")
    return elements[offset + index]
  }
}
