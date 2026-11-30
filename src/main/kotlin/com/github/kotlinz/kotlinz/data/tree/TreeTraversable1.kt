package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Traversable1
import com.github.kotlinz.kotlinz.type.applicative.Apply

/** Traversable1 instance for [Tree]: traverses with an [Apply], running the effects in pre-order. */
interface TreeTraversable1: Traversable1<Tree.T>, TreeTraversable, TreeFoldable1 {
  override fun <G, A, B> traverse1(apply: Apply<G>, f: (A) -> K1<G, B>, v: K1<Tree.T, A>): K1<G, K1<Tree.T, B>> =
    traverseTree(apply, f, Tree.narrow(v))
}
