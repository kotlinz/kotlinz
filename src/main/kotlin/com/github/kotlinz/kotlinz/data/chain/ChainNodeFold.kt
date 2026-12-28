package com.github.kotlinz.kotlinz.data.chain

import java.util.IdentityHashMap

/** Evaluates each distinct node once per fold, combining shared results in chain order. */
internal fun <A, B: Any> ChainNode<A>.foldMemoized(
  empty: B,
  single: (A) -> B,
  segment: (Iterator<A>) -> B,
  combine: (B, B) -> B,
): B {
  val results = IdentityHashMap<ChainNode<A>, B>()
  val visit = DeepRecursiveFunction<ChainNode<A>, B> { node ->
    results[node]?.let { return@DeepRecursiveFunction it }
    val result = when (node) {
      is ChainNode.Empty -> empty
      is ChainNode.Single -> single(node.value)
      is ChainNode.Wrap -> segment(node.values.iterator())
      is ChainNode.Sequential -> segment(node.iterator())
      is ChainNode.Concat -> combine(callRecursive(node.left), callRecursive(node.right))
    }
    results[node] = result
    result
  }
  return visit(this)
}
