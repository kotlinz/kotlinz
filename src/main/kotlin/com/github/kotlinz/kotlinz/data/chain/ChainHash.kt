package com.github.kotlinz.kotlinz.data.chain

import java.util.IdentityHashMap

internal fun <A> ChainNode<A>.listHashCode(): Int {
  val hashes = IdentityHashMap<ChainNode<A>, SegmentHash>()
  val stack = ArrayDeque<ChainNode<A>>()
  stack.addLast(this)
  while (stack.isNotEmpty()) {
    val node = stack.last()
    val hash = when (node) {
      is ChainNode.Empty -> SegmentHash(1, 0)
      is ChainNode.Single -> SegmentHash(31, node.value.hashCode())
      is ChainNode.Wrap -> node.values.iterator().segmentHash()
      is ChainNode.Sequential -> node.iterator().segmentHash()
      is ChainNode.Concat -> {
        val left = hashes[node.left]
        val right = hashes[node.right]
        when {
          left == null -> {
            stack.addLast(node.left)
            continue
          }
          right == null -> {
            stack.addLast(node.right)
            continue
          }
          else -> left + right
        }
      }
    }
    hashes[stack.removeLast()] = hash
  }
  return hashes.getValue(this).applyTo(1)
}

// A segment transforms an incoming list hash h into h * 31^size + contribution.
private class SegmentHash(val multiplier: Int, val contribution: Int) {
  fun applyTo(hash: Int): Int = hash * multiplier + contribution

  operator fun plus(right: SegmentHash): SegmentHash =
    SegmentHash(multiplier * right.multiplier, right.applyTo(contribution))
}

private fun Iterator<*>.segmentHash(): SegmentHash {
  var multiplier = 1
  var contribution = 0
  for (element in this) {
    multiplier *= 31
    contribution = 31 * contribution + element.hashCode()
  }
  return SegmentHash(multiplier, contribution)
}
