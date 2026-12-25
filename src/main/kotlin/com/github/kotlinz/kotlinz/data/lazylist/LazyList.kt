package com.github.kotlinz.kotlinz.data.lazylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.fxReplay
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid
import java.util.IdentityHashMap

/**
 * A lazy, possibly infinite list whose cells are evaluated on demand.
 *
 * Successful cell evaluations are memoized. If evaluation throws an exception, the next access
 * that needs the cell retries the evaluation. Lazy transformations such as [fmap], [bind] and
 * [take] can be applied to infinite lists. Operations that must visit every
 * element ([foldl], [traverse], [toList], [hashCode]) only terminate on finite lists.
 *
 * [equals] returns `false` at the first unequal pair of elements or when one list ends before
 * the other. It returns `true` when both lists end together or reach the same tail by reference.
 * Comparing a list with itself returns immediately, even for infinite lists. Comparing two
 * independent infinite lists with equal elements may run forever.
 *
 * Instances: Functor, Applicative, Monad, Alternative, Foldable, Traversable (finite lists),
 * Semialign, Align, Zip, Filterable, Witherable (finite lists).
 *
 * ```kotlin
 * val naturals = LazyList.iterate(0) { it + 1 }
 * (naturals fmap { it * it }).take(4).toList() // [0, 1, 4, 9]
 * LazyList.fx { lazyListOf(1, 2).bind() * 10 } // LazyList(10, 20)
 * ```
 */
class LazyList<A> private constructor(
  private val cell: Lazy<Cell<A>>?,
  @Volatile private var append: Append<A>? = null,
  private val pending: PendingCell<A>? = null
): K1<LazyList.T, A> {
  /** Witness type used to encode `LazyList` as a higher-kinded `K1<LazyList.T, A>`. */
  class T

  internal sealed class Cell<A> {
    class Nil<A>: Cell<A>()
    class Cons<A>(val head: A, val tail: LazyList<A>): Cell<A>()
  }

  // Clearing the volatile append publishes its result and releases the operands.
  private var appendResult: Cell<A>? = null

  @Suppress("UNCHECKED_CAST")
  internal val step: Cell<A> get() = cell?.value ?: evaluatedCell() ?: evaluateCell(this) as Cell<A>

  internal fun concat(other: LazyList<A>): LazyList<A> = LazyList(null, Append(this, other))

  companion object {
    /** Downcasts a higher-kinded `K1<LazyList.T, A>` back to [LazyList]. */
    fun <A> narrow(v: K1<T, A>): LazyList<A> = v as LazyList<A>

    internal fun <A> of(step: () -> Cell<A>): LazyList<A> = LazyList(lazy(step))

    internal fun <A> pending(step: suspend CellScope.() -> Cell<A>): LazyList<A> =
      LazyList(null, pending = PendingCell(step))

    // Bind tails contain appends, so both use the same heap-backed evaluation stack.
    private val evaluateCell = DeepRecursiveFunction<LazyList<*>, Cell<*>> { list ->
      with(list) { evaluate() }
    }

    /** The empty list. */
    fun <A> empty(): LazyList<A> = of { Cell.Nil() }
    /** A list with [head] followed by the lazily computed [tail]. */
    fun <A> cons(head: A, tail: () -> LazyList<A>): LazyList<A> = of { Cell.Cons(head, defer(tail)) }
    /** Defers building a list until it is first inspected. */
    fun <A> defer(f: () -> LazyList<A>): LazyList<A> = pending { readCell(f()) }
    /** Snapshots [values] and constructs the cells of the finite list on demand. */
    fun <A> fromList(values: List<A>): LazyList<A> = fromSnapshot(ArrayList(values), 0)
    /** The infinite list `seed, f(seed), f(f(seed)), ...`. */
    fun <A> iterate(seed: A, f: (A) -> A): LazyList<A> = cons(seed) { iterate(f(seed), f) }
    /** The infinite list repeating [value]. */
    fun <A> repeat(value: A): LazyList<A> {
      lateinit var list: LazyList<A>
      list = of { Cell.Cons(value, list) }
      return list
    }
    /** Builds a list from [seed], stopping when [f] returns [Maybe.None]. */
    fun <S, A> unfold(seed: S, f: (S) -> Maybe<Pair<A, S>>): LazyList<A> = of {
      when (val next = f(seed)) {
        is Maybe.Just -> Cell.Cons(next.value.first, unfold(next.value.second, f))
        is Maybe.None -> Cell.Nil()
      }
    }

    // Monad
    /** Creates a singleton list. */
    fun <A> pure(v: A): LazyList<A> = monad.pure(v)
    /** Flattens a list of lists lazily. */
    fun <A> join(v: K1<T, K1<T, A>>): LazyList<A> = monad.join(v)
    /** Runs a monad comprehension; the block is replayed for every bound element (non-deterministic choice). */
    fun <A> fx(block: suspend MonadScope<T>.() -> A): LazyList<A> = narrow(monad.fxReplay(block))

    // Traversable
    /** Turns a finite list of `G` effects into a `G` effect of a list. */
    fun <G, A> sequence(applicative: Applicative<G>, v: K1<T, K1<G, A>>): K1<G, K1<T, A>> = traversable.sequence(applicative, v)

    // Align
    /** Returns the empty list, the identity of [align]. */
    fun <A> nil(): LazyList<A> = zip.nil()

    private fun <A> fromSnapshot(snapshot: ArrayList<A>, index: Int): LazyList<A> = of {
      if (index == snapshot.size) Cell.Nil() else Cell.Cons(snapshot[index], fromSnapshot(snapshot, index + 1))
    }

    private val monad = object: LazyListMonad {}
    private val alternative = object: LazyListAlternative {}
    private val traversable = object: LazyListTraversable {}
    private val witherable = object: LazyListWitherable {}
    private val zip = object: LazyListZip, LazyListAlign {}
  }

  /** Returns the first element and the rest, or [Maybe.None] when empty. */
  fun uncons(): Maybe<Pair<A, LazyList<A>>> = when (val s = step) {
    is Cell.Cons -> Maybe.Just(Pair(s.head, s.tail))
    is Cell.Nil -> Maybe.None()
  }
  /** Returns the first element, or [Maybe.None] when empty. */
  fun head(): Maybe<A> = uncons() fmap { it.first }
  /** Returns true when the list has no elements; forces only the first cell. */
  fun isEmpty(): Boolean = step is Cell.Nil
  /** Lazily concatenates [other] after this list. */
  operator fun plus(other: LazyList<A>): LazyList<A> = alternative.orElse(this, other)
  /** The first [n] elements. */
  fun take(n: Int): LazyList<A> =
    if (n <= 0) empty() else consOrNil { Cell.Cons(it.head, it.tail.take(n - 1)) }
  /** The list without its first [n] elements. */
  fun drop(n: Int): LazyList<A> = pending {
    var current = this@LazyList
    repeat(n) {
      when (val cell = readCell(current)) {
        is Cell.Cons -> current = cell.tail
        is Cell.Nil -> return@pending cell
      }
    }
    readCell(current)
  }
  /** The longest prefix whose elements satisfy [p]. */
  fun takeWhile(p: (A) -> Boolean): LazyList<A> = consOrNil {
    if (p(it.head)) Cell.Cons(it.head, it.tail.takeWhile(p)) else Cell.Nil()
  }
  /** Forces every element into a [List]; only terminates for finite lists. */
  fun toList(): List<A> = asSequence().toList()
  /** Views this list as a Kotlin [Sequence] that forces cells as it is iterated. */
  fun asSequence(): Sequence<A> = Sequence { cells().map { it.head }.iterator() }

  // Monad
  /** Applies [f] to every element lazily. */
  infix fun <B> fmap(f: (A) -> B): LazyList<B> = monad.fmap(f, this)
  /** Applies every function in [f] to every element. */
  infix fun <B> ap(f: K1<T, (A) -> B>): LazyList<B> = monad.ap(f, this)
  /** Maps each element to a list and concatenates the results lazily. */
  infix fun <B> bind(f: (A) -> K1<T, B>): LazyList<B> = monad.bind(f, this)

  // Alternative
  /** Lazily concatenates this list with [m]. */
  infix fun orElse(m: K1<T, A>): LazyList<A> = alternative.orElse(this, m)

  // Foldable
  /** Folds the elements from the left; only terminates for finite lists. */
  fun <B> foldl(initial: B, f: (B, A) -> B): B = traversable.foldl(initial, f, this)
  /** Folds the elements from the right; only terminates for finite lists. */
  fun <B> foldr(initial: B, f: (A, B) -> B): B = traversable.foldr(initial, f, this)
  /** Maps each element into the Monoid [M] and combines the results. */
  fun <M: Monoid<*, M>> foldMap(type: Class<M>, f: (A) -> M): M = traversable.foldMap(type, f, this)

  fun <B> foldMap(monoid: MonoidOf<B>, f: (A) -> B): B = traversable.foldMap(monoid, f, this)

  // Traversable
  /** Applies an effectful [f] to each element of a finite list and collects the results inside [applicative]. */
  fun <G, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>): K1<G, K1<T, B>> = traversable.traverse(applicative, f, this)

  // Filterable / Witherable
  /** Maps every element with [f] lazily, keeping only the [Maybe.Just] results. */
  infix fun <B> mapFilter(f: (A) -> Maybe<B>): LazyList<B> = witherable.mapFilter(f, this)
  /** Keeps only the elements satisfying [p] lazily. */
  infix fun filter(p: (A) -> Boolean): LazyList<A> = witherable.filter(p, this)
  /** Maps every element with the partial function [f] lazily, dropping the elements it maps to `null`. */
  infix fun <B: Any> collect(f: (A) -> B?): LazyList<B> = witherable.collect(f, this)
  /** Runs the effectful [f] on every element, keeping the [Maybe.Just] results inside the effect. */
  fun <G, B> wither(applicative: Applicative<G>, f: (A) -> K1<G, Maybe<B>>): K1<G, K1<T, B>> = witherable.wither(applicative, f, this)
  /** Keeps only the elements for which the effectful predicate [p] yields true. */
  fun <G> filterA(applicative: Applicative<G>, p: (A) -> K1<G, Boolean>): K1<G, K1<T, A>> = witherable.filterA(applicative, p, this)

  // Semialign / Zip
  /** Pairs this list with [m] by index lazily, keeping the leftover elements of the longer one. */
  infix fun <B> align(m: K1<T, B>): LazyList<Ior<A, B>> = zip.align(this, m)
  /** Pairs this list with [m] by index lazily, truncating to the shorter one. */
  infix fun <B> zip(m: K1<T, B>): LazyList<Pair<A, B>> = zip.zip(this, m)
  /** Combines this list with [m] by index lazily using [f], truncating to the shorter one. */
  fun <B, C> zipWith(m: K1<T, B>, f: (A, B) -> C): LazyList<C> = zip.zipWith(f, this, m)

  /** Compares elements until a mismatch, the end of a list, or a shared tail. */
  override fun equals(other: Any?): Boolean = other is LazyList<*> && sameElements(this, other)
  override fun hashCode(): Int = asSequence().fold(1) { hash, element -> 31 * hash + (element?.hashCode() ?: 0) }
  /** Shows only evaluated cells, ending with `?` for an unevaluated tail or `<cycle>` for a repeated cell. */
  override fun toString(): String = "LazyList(" + evaluatedPrefix().joinToString(", ") + ")"

  private fun consOrNil(f: (Cell.Cons<A>) -> Cell<A>): LazyList<A> = pending {
    when (val cell = readCell(this@LazyList)) {
      is Cell.Cons -> f(cell)
      is Cell.Nil -> cell
    }
  }

  private fun evaluatedPrefix(): List<String> = buildList {
    val visited = IdentityHashMap<Cell.Cons<A>, Unit>()
    var cell = evaluatedCell()
    while (cell is Cell.Cons) {
      if (visited.put(cell, Unit) != null) {
        add("<cycle>")
        return@buildList
      }
      add(cell.head.toString())
      cell = cell.tail.evaluatedCell()
    }
    if (cell == null) add("?")
  }

  private suspend fun CellScope.evaluate(): Cell<A> =
    append?.let { with(it) { step(this@LazyList) } }
      ?: pending?.let { with(it) { step() } }
      ?: cell?.value ?: checkNotNull(appendResult)

  private fun evaluatedCell(): Cell<A>? = when {
    pending != null -> pending.evaluated
    append != null -> null
    cell == null -> appendResult
    cell.isInitialized() -> cell.value
    else -> null
  }

  private fun memoizeAppend(result: Cell<A>): Cell<A> = synchronized(this) {
    appendResult ?: result.also {
      appendResult = it
      append = null
    }
  }

  private class Append<A>(val left: LazyList<A>, val right: LazyList<A>) {
    suspend fun CellScope.step(owner: LazyList<A>): Cell<A> {
      val pending = ArrayDeque<AppendFrame<A>>()
      pending.addLast(AppendFrame(owner, right))
      var current = left
      while (true) {
        val nested = current.append
        if (nested != null) {
          pending.addLast(AppendFrame(current, nested.right))
          current = nested.left
          continue
        }

        when (val cell = readCell(current)) {
          is Cell.Cons -> return pending.complete(cell)
          is Cell.Nil -> current = pending.nextAfterEmpty(cell) ?: return cell
        }
      }
    }

    private fun ArrayDeque<AppendFrame<A>>.nextAfterEmpty(cell: Cell.Nil<A>): LazyList<A>? {
      while (isNotEmpty()) {
        val frame = last()
        val right = frame.right
        if (right != null) {
          frame.right = null
          return right
        }
        removeLast().owner.memoizeAppend(cell)
      }
      return null
    }

    private fun ArrayDeque<AppendFrame<A>>.complete(cell: Cell.Cons<A>): Cell<A> {
      // Keep the requested tail right-associated so traversing it does not revisit the left spine.
      val remaining = fold<AppendFrame<A>, LazyList<A>?>(null) { rest, frame ->
        frame.right?.let { right -> rest?.let { right.concat(it) } ?: right } ?: rest
      }
      var prefix = cell
      while (size > 1) {
        val frame = removeLast()
        prefix = frame.owner.memoizeAppend(prefix.appendRight(frame.right)) as Cell.Cons<A>
      }
      return removeLast().owner.memoizeAppend(cell.appendRight(remaining))
    }

    private fun Cell.Cons<A>.appendRight(right: LazyList<A>?): Cell.Cons<A> =
      right?.let { Cell.Cons(head, tail.concat(it)) } ?: this
  }

  private class AppendFrame<A>(val owner: LazyList<A>, var right: LazyList<A>?)
}

/** Creates a finite [LazyList] from the given values. */
fun <A> lazyListOf(vararg values: A): LazyList<A> = LazyList.fromList(values.toList())
/** Converts this [List] to a [LazyList]. */
fun <A> List<A>.toLazyList(): LazyList<A> = LazyList.fromList(this)

private tailrec fun sameElements(a: LazyList<*>, b: LazyList<*>): Boolean {
  if (a === b) return true
  val left = a.step
  val right = b.step
  return when {
    left is LazyList.Cell.Cons && right is LazyList.Cell.Cons && left.head == right.head ->
      sameElements(left.tail, right.tail)
    else -> left is LazyList.Cell.Nil && right is LazyList.Cell.Nil
  }
}
