package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.data.maybe.Maybe

/** Internal tree representation of a [Chain]; [Concat] never holds an empty child. */
internal sealed class ChainNode<A>(val size: Int) {
  class Empty<A>: ChainNode<A>(0)
  class Single<A>(val value: A): ChainNode<A>(1)
  class Wrap<A>(val values: List<A>): ChainNode<A>(values.size)
  class Sequential<A> private constructor(
    private val values: List<A>,
    private val offset: Int,
    remaining: Int,
    private val cursor: Lazy<Iterator<A>>,
  ): ChainNode<A>(remaining) {
    constructor(values: List<A>): this(values, 0, values.size, lazy { values.iterator() })

    // Only the next remainder can advance the cursor after this split is cached.
    val split: Pair<A, Chain<A>> by lazy {
      val head = cursor.value.next()
      val tail = if (size == 1) Chain.empty() else Chain(Sequential(values, offset + 1, size - 1, cursor))
      Pair(head, tail)
    }

    fun iterator(): Iterator<A> = if (offset == 0) values.iterator() else values.listIterator(offset)

    fun <B> foldRight(initial: B, f: (A, B) -> B): B {
      val iterator = values.listIterator(offset + size)
      var acc = initial
      repeat(size) { acc = f(iterator.previous(), acc) }
      return acc
    }
  }
  class Concat<A>(val left: ChainNode<A>, val right: ChainNode<A>): ChainNode<A>(Math.addExact(left.size, right.size))

  /** Splits off the first element by walking down the left spine, without recursion. */
  fun uncons(): Maybe<Pair<A, Chain<A>>> {
    var leaf = this
    var suffix: ChainNode<A>? = null
    while (leaf is Concat) {
      // Each right child belongs before the suffix already collected.
      val right = leaf.right
      suffix = suffix?.let { Concat(right, it) } ?: right
      leaf = leaf.left
    }
    val rest = suffix?.let { Chain(it) } ?: Chain.empty()
    return when (leaf) {
      is Single -> Maybe.Just(Pair(leaf.value, rest))
      is Wrap -> Maybe.Just(Pair(leaf.values.first(), Chain.fromList(leaf.values.subList(1, leaf.size)) + rest))
      is Sequential -> {
        val (head, tail) = leaf.split
        Maybe.Just(Pair(head, tail + rest))
      }
      is Empty -> Maybe.None()
      is Concat -> error("Expected a leaf after descending the left spine")
    }
  }
}

internal tailrec fun <A> ChainNode<A>.firstOrNone(): Maybe<A> = when (this) {
  is ChainNode.Empty -> Maybe.None()
  is ChainNode.Single -> Maybe.Just(value)
  is ChainNode.Wrap -> Maybe.Just(values.first())
  is ChainNode.Sequential -> Maybe.Just(split.first)
  is ChainNode.Concat -> left.firstOrNone()
}

internal fun <A, B> ChainNode<A>.foldRight(initial: B, f: (A, B) -> B): B {
  val stack = ArrayDeque<ChainNode<A>>()
  stack.addLast(this)
  var acc = initial
  while (stack.isNotEmpty()) {
    when (val node = stack.removeLast()) {
      is ChainNode.Empty -> Unit
      is ChainNode.Single -> acc = f(node.value, acc)
      is ChainNode.Wrap -> acc = node.values.foldRight(acc, f)
      is ChainNode.Sequential -> acc = node.foldRight(acc, f)
      is ChainNode.Concat -> {
        stack.addLast(node.left)
        stack.addLast(node.right)
      }
    }
  }
  return acc
}

/** Iterates a [ChainNode] tree in order using an explicit stack. */
internal class ChainIterator<A>(root: ChainNode<A>): Iterator<A> {
  private val stack = ArrayDeque<ChainNode<A>>().apply { addLast(root) }
  private var single: ChainNode.Single<A>? = null
  private var current: Iterator<A>? = null

  companion object {
    fun elementsEqual(left: ChainNode<*>, right: ChainNode<*>): Boolean {
      if (left.size != right.size) return false
      val a = ChainIterator(left)
      val b = ChainIterator(right)
      val seen = HashSet<Pair<ChainNode<*>, ChainNode<*>>>()
      var remaining = left.size
      while (remaining > 0) {
        val x = a.pendingNode()
        val y = b.pendingNode()
        // Nodes use identity equality. A pair can recur only after both segments
        // have been consumed, and any mismatch returns before then.
        when {
          x != null && y != null && (x === y || (x.size == y.size && !seen.add(x to y))) -> {
            a.stack.removeLast()
            b.stack.removeLast()
            remaining -= x.size
          }
          // Expand the larger segment first so a shared child can align with the smaller one.
          x is ChainNode.Concat && y != null && x.size >= y.size -> a.expandNext()
          y is ChainNode.Concat && x != null -> b.expandNext()
          else -> {
            if (a.next() != b.next()) return false
            remaining--
          }
        }
      }
      return true
    }
  }

  override fun hasNext(): Boolean {
    while (single == null && current?.hasNext() != true) {
      current = null
      if (stack.isEmpty()) return false
      expandNext()
    }
    return true
  }

  override fun next(): A {
    if (!hasNext()) throw NoSuchElementException()
    single?.let {
      single = null
      return it.value
    }
    return checkNotNull(current).next()
  }

  private fun pendingNode(): ChainNode<A>? =
    if (single == null && current?.hasNext() != true) stack.lastOrNull() else null

  private fun expandNext() {
    when (val node = stack.removeLast()) {
      is ChainNode.Empty -> Unit
      is ChainNode.Single -> single = node
      is ChainNode.Wrap -> current = node.values.iterator()
      is ChainNode.Sequential -> current = node.iterator()
      is ChainNode.Concat -> {
        stack.addLast(node.right)
        stack.addLast(node.left)
      }
    }
  }
}
