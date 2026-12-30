package com.github.kotlinz.kotlinz.data.chain

internal fun <A, B, C> combineSegments(
  left: Chain<A>,
  right: Chain<B>,
  keepSuffix: Boolean,
  combine: (Chain<A>, Chain<B>) -> Chain<C>,
): Chain<C> {
  if (left.node !is ChainNode.Concat && right.node !is ChainNode.Concat) return combine(left, right)

  // ChainNode uses identity equality, so keys never compare elements or walk subtrees.
  val results = HashMap<Pair<ChainNode<A>, ChainNode<B>>, Chain<C>>()
  val emptyLeft = ChainNode.Empty<A>()
  val emptyRight = ChainNode.Empty<B>()
  val visit = DeepRecursiveFunction<Pair<ChainNode<A>, ChainNode<B>>, Chain<C>> { nodes ->
    results[nodes]?.let { return@DeepRecursiveFunction it }
    val (a, b) = nodes
    val result = when {
      !keepSuffix && (a is ChainNode.Empty || b is ChainNode.Empty) -> Chain.empty()
      a is ChainNode.Concat && b is ChainNode.Concat && a.left.size == b.left.size ->
        callRecursive(a.left to b.left) + callRecursive(a.right to b.right)
      a is ChainNode.Concat && b is ChainNode.Empty ->
        callRecursive(a.left to b) + callRecursive(a.right to b)
      b is ChainNode.Concat && a is ChainNode.Empty ->
        callRecursive(a to b.left) + callRecursive(a to b.right)
      else -> {
        val x = Segment(a, emptyLeft)
        val y = Segment(b, emptyRight)
        if (matchPrefixes(x, y)) {
          callRecursive(x.prefix to y.prefix) + callRecursive(x.suffix to y.suffix)
        } else {
          combine(Chain(a), Chain(b))
        }
      }
    }
    results[nodes] = result
    result
  }
  return visit(left.node to right.node)
}

// Walk the larger prefix down its left spine, keeping the skipped right children in order.
private fun <A, B> matchPrefixes(left: Segment<A>, right: Segment<B>): Boolean {
  do {
    val comparison = left.prefix.size.compareTo(right.prefix.size)
    if (comparison >= 0 && !left.descend()) return false
    if (comparison <= 0 && !right.descend()) return false
  } while (left.prefix.size != right.prefix.size)
  return true
}

private class Segment<A>(var prefix: ChainNode<A>, var suffix: ChainNode<A>) {
  fun descend(): Boolean {
    val node = prefix as? ChainNode.Concat ?: return false
    prefix = node.left
    suffix = if (suffix is ChainNode.Empty) node.right else ChainNode.Concat(node.right, suffix)
    return true
  }
}
