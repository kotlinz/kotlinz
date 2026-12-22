package com.github.kotlinz.kotlinz.data.lazylist

import com.github.kotlinz.kotlinz.data.lazylist.LazyList.Cell
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import java.util.concurrent.locks.ReentrantLock

internal typealias CellScope = DeepRecursiveScope<LazyList<*>, Cell<*>>

@Suppress("UNCHECKED_CAST")
internal suspend fun <A> CellScope.readCell(list: LazyList<A>): Cell<A> = callRecursive(list) as Cell<A>

/** Lazily applies [f] to every element. */
internal fun <A, B> LazyList<A>.mapLazy(f: (A) -> B): LazyList<B> = LazyList.pending {
  when (val s = readCell(this@mapLazy)) {
    is Cell.Cons -> Cell.Cons(f(s.head), s.tail.mapLazy(f))
    is Cell.Nil -> Cell.Nil()
  }
}

/** Skips rejected elements until the next result is available. */
internal fun <A, B> LazyList<A>.mapFilterLazy(f: (A) -> Maybe<B>): LazyList<B> =
  LazyList.pending { mapFilterCell(this@mapFilterLazy, f) }

private suspend fun <A, B> CellScope.mapFilterCell(source: LazyList<A>, f: (A) -> Maybe<B>): Cell<B> {
  var current = source
  while (true) {
    val cell = readCell(current) as? Cell.Cons ?: return Cell.Nil()
    when (val mapped = f(cell.head)) {
      is Maybe.Just -> return Cell.Cons(mapped.value, cell.tail.mapFilterLazy(f))
      is Maybe.None -> current = cell.tail
    }
  }
}

/** Lazily maps every element to a list and concatenates the results, skipping empty results without recursion. */
internal fun <A, B> LazyList<A>.concatMap(f: (A) -> LazyList<B>): LazyList<B> =
  LazyList.pending { concatMapCell(this@concatMap, f) }

private suspend fun <A, B> CellScope.concatMapCell(source: LazyList<A>, f: (A) -> LazyList<B>): Cell<B> {
  var current = source
  while (true) {
    val cell = readCell(current) as? Cell.Cons ?: return Cell.Nil()
    val mapped = readCell(f(cell.head))
    if (mapped is Cell.Cons) {
      return Cell.Cons(mapped.head, mapped.tail.concat(cell.tail.concatMap(f)))
    }
    current = cell.tail
  }
}

/** The non-empty cells of this list, in order. */
internal fun <A> LazyList<A>.cells(): Sequence<Cell.Cons<A>> =
  generateSequence(step as? Cell.Cons) { it.tail.step as? Cell.Cons }

// Keep successful intermediate cells shared, while allowing failed evaluations to be retried.
internal class PendingCell<A>(private var compute: (suspend CellScope.() -> Cell<A>)?) {
  private val lock = ReentrantLock()

  @Volatile
  var evaluated: Cell<A>? = null
    private set

  suspend fun CellScope.step(): Cell<A> {
    evaluated?.let { return it }
    lock.lock()
    try {
      return evaluated ?: checkNotNull(compute)(this).also {
        evaluated = it
        compute = null
      }
    } finally {
      lock.unlock()
    }
  }
}
