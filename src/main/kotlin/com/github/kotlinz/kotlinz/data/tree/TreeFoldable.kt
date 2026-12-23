package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [Tree], visiting the nodes in pre-order. */
interface TreeFoldable: Foldable<Tree.T> {
  override fun <A> firstOrNone(v: K1<Tree.T, A>): Maybe<A> = Maybe.Just(Tree.narrow(v).root)

  override fun <A, B> firstMap(v: K1<Tree.T, A>, f: (A) -> Maybe<B>): Maybe<B> {
    val tree = Tree.narrow(v)
    val result = f(tree.root)
    if (result is Maybe.Just) return result
    tree.children.forEach { child ->
      val match = firstMap(child, f)
      if (match is Maybe.Just) return match
    }
    return result
  }

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<Tree.T, A>): B = Tree.narrow(v).foldNodesLeft(initial, f)
  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<Tree.T, A>): B = Tree.narrow(v).foldNodesRight(initial, f)
  override fun <A> toList(v: K1<Tree.T, A>): List<A> = Tree.narrow(v).flatten()
  override fun <A> length(v: K1<Tree.T, A>): Int = Tree.narrow(v).size()
  override fun <A> isEmpty(v: K1<Tree.T, A>): Boolean = false
}

private fun <A, B> Tree<A>.foldNodesLeft(initial: B, f: (B, A) -> B): B =
  children.fold(f(initial, root)) { acc, child -> child.foldNodesLeft(acc, f) }

private fun <A, B> Tree<A>.foldNodesRight(initial: B, f: (A, B) -> B): B =
  f(root, children.foldRight(initial) { child, acc -> child.foldNodesRight(acc, f) })
