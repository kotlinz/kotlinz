package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [Chain]. */
interface ChainFoldable: Foldable<Chain.T> {
  override fun <A> firstOrNone(v: K1<Chain.T, A>): Maybe<A> {
    val iterator = Chain.narrow(v).iterator()
    return if (iterator.hasNext()) Maybe.Just(iterator.next()) else Maybe.None()
  }

  override fun <A, B> firstMap(v: K1<Chain.T, A>, f: (A) -> Maybe<B>): Maybe<B> =
    Chain.narrow(v).asSequence().map(f).firstOrNull { it is Maybe.Just } ?: Maybe.None()

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<Chain.T, A>): B = Chain.narrow(v).fold(initial, f)
  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<Chain.T, A>): B = Chain.narrow(v).node.foldRight(initial, f)
  override fun <A> toList(v: K1<Chain.T, A>): List<A> = Chain.narrow(v).toList()
  override fun <A> length(v: K1<Chain.T, A>): Int = Chain.narrow(v).size
  override fun <A> isEmpty(v: K1<Chain.T, A>): Boolean = Chain.narrow(v).isEmpty()
}

private fun <A, B> ChainNode<A>.foldRight(initial: B, f: (A, B) -> B): B {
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
