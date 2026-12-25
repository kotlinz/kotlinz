package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad
import java.util.IdentityHashMap

/** Monad instance for [Chain]; [bind] concatenates the produced chains in O(1) each. */
interface ChainMonad: Monad<Chain.T>, ChainApplicative {
  override fun <A> join(v: K1<Chain.T, K1<Chain.T, A>>): Chain<A> {
    val results = IdentityHashMap<ChainNode<K1<Chain.T, A>>, Chain<A>>()
    val visit = DeepRecursiveFunction<ChainNode<K1<Chain.T, A>>, Chain<A>> { node ->
      results[node]?.let { return@DeepRecursiveFunction it }
      val result = when (node) {
        is ChainNode.Concat -> callRecursive(node.left) + callRecursive(node.right)
        is ChainNode.Single -> Chain.narrow(node.value)
        else -> Chain(node).fold(Chain.empty<A>()) { acc, inner -> acc + Chain.narrow(inner) }
      }
      results[node] = result
      result
    }
    return visit(Chain.narrow(v).node)
  }

  override fun <A, B> bind(f: (A) -> K1<Chain.T, B>, v: K1<Chain.T, A>): Chain<B> =
    Chain.narrow(v).fold(Chain.empty()) { acc, a -> acc + Chain.narrow(f(a)) }
}
