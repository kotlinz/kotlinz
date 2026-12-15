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
      else -> Maybe.None()
    }
  }
}

/** Iterates a [ChainNode] tree in order using an explicit stack. */
internal class ChainIterator<A>(root: ChainNode<A>): Iterator<A> {
  private val stack = ArrayDeque(listOf(root))
  private var current: Iterator<A> = emptyList<A>().iterator()

  override fun hasNext(): Boolean = advance().hasNext()
  override fun next(): A = advance().next()

  private fun advance(): Iterator<A> {
    while (!current.hasNext() && stack.isNotEmpty()) expand(stack.removeLast())
    return current
  }

  private fun expand(node: ChainNode<A>) {
    when (node) {
      is ChainNode.Empty -> Unit
      is ChainNode.Single -> current = listOf(node.value).iterator()
      is ChainNode.Wrap -> current = node.values.iterator()
      is ChainNode.Sequential -> current = node.iterator()
      is ChainNode.Concat -> stack.addAll(listOf(node.right, node.left))
    }
  }
}
