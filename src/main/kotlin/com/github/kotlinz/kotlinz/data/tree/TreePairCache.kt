package com.github.kotlinz.kotlinz.data.tree

import java.util.IdentityHashMap

internal class TreePairCache<A, B, C> {
  private val results = IdentityHashMap<Tree<A>, IdentityHashMap<Tree<B>, Tree<C>>>()

  fun getOrPut(left: Tree<A>, right: Tree<B>, build: () -> Tree<C>): Tree<C> =
    results.getOrPut(left) { IdentityHashMap(1) }.getOrPut(right, build)
}
