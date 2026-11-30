package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.type.Traversable
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.applicative.Apply

/** Traversable instance for [Tree], running the effects in pre-order. */
interface TreeTraversable: Traversable<Tree.T>, TreeFunctor, TreeFoldable {
  override fun <G, A, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>, v: K1<Tree.T, A>): K1<G, K1<Tree.T, B>> =
    traverseTree(applicative, f, Tree.narrow(v))
}

internal fun <G, A, B> traverseTree(apply: Apply<G>, f: (A) -> K1<G, B>, tree: Tree<A>): K1<G, K1<Tree.T, B>> {
  val root = f(tree.root)
  if (tree.children.isEmpty()) return apply.fmap({ b: B -> Tree.leaf(b) }, root)

  val children = tree.children.map { child -> traverseTree(apply, f, child) }
  val last = apply.fmap({ child: K1<Tree.T, B> -> Chain.one(Tree.narrow(child)) }, children.last())
  val ordered = children.dropLast(1).foldRight(last) { child, rest ->
    apply.ap(apply.fmap({ t: K1<Tree.T, B> -> { ts: Chain<Tree<B>> -> ts.prepend(Tree.narrow(t)) } }, child), rest)
  }
  val buildNode: (B) -> (Chain<Tree<B>>) -> K1<Tree.T, B> = { b -> { ts -> Tree(b, ts.toList()) } }
  val node = apply.fmap(buildNode, root)
  return apply.ap(node, ordered)
}
