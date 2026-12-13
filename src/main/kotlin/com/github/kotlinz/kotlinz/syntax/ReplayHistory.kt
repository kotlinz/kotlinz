package com.github.kotlinz.kotlinz.syntax

// Chunks grow from newest to oldest, with only the two newest allowed to have equal sizes.
internal class ReplayHistory private constructor(private val newest: Chunk?) {
  fun append(value: Any?): ReplayHistory {
    val leaf = Leaf(value)
    val older = newest?.older
    val chunk = if (newest != null && older != null && newest.tree.size == older.tree.size) {
      // Merge a single pair of equal-sized chunks, keeping their values before the new leaf.
      Chunk(Branch(Branch(older.tree, newest.tree), leaf), older.older)
    } else {
      Chunk(leaf, newest)
    }
    return ReplayHistory(chunk)
  }

  // Each replay traverses the shared trees with its own logarithmic stack.
  fun iterator(): Iterator<Any?> {
    val pending = ArrayDeque<Tree>()
    var chunk = newest
    while (chunk != null) {
      pending.addLast(chunk.tree)
      chunk = chunk.older
    }

    return object : Iterator<Any?> {
      override fun hasNext(): Boolean = pending.isNotEmpty()

      override fun next(): Any? {
        var tree = pending.removeLast()
        while (tree is Branch) {
          pending.addLast(tree.right)
          tree = tree.left
        }
        return (tree as Leaf).value
      }
    }
  }

  companion object {
    val Empty = ReplayHistory(null)
  }

  private class Chunk(val tree: Tree, val older: Chunk?)

  private sealed class Tree(val size: Int)

  private class Leaf(val value: Any?) : Tree(1)

  private class Branch(val left: Tree, val right: Tree) : Tree(left.size + right.size)
}
