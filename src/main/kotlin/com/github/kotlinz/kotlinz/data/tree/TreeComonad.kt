package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Comonad
import java.util.IdentityHashMap

/** Comonad instance for [Tree]; [duplicate] replaces every node with the subtree rooted at it. */
interface TreeComonad: Comonad<Tree.T>, TreeCopointed, TreeFunctor {
  override fun <A> duplicate(v: K1<Tree.T, A>): Tree<K1<Tree.T, A>> {
    val copies = IdentityHashMap<Tree<A>, Tree<K1<Tree.T, A>>>()
    fun copy(tree: Tree<A>): Tree<K1<Tree.T, A>> = copies.getOrPut(tree) {
      Tree(tree, tree.children.map { copy(it) })
    }
    return copy(Tree.narrow(v))
  }

  override fun <A, B> extend(f: (K1<Tree.T, A>) -> B, v: K1<Tree.T, A>): Tree<B> {
    val tree = Tree.narrow(v)
    return Tree(f(tree), tree.children.map { extend(f, it) })
  }
}
