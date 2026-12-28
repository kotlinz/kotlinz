package com.github.kotlinz.kotlinz.data.tree

import java.util.IdentityHashMap

internal class TreeRebuilder<A, B>(private val build: (Tree<A>, List<Tree<B>>) -> Tree<B>) {
  private val results = IdentityHashMap<Tree<A>, Tree<B>>()

  fun rebuild(tree: Tree<A>): Tree<B> = results.getOrPut(tree) {
    build(tree, tree.children.map { rebuild(it) })
  }
}
