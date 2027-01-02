package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.writer.traverseWriter
import com.github.kotlinz.kotlinz.type.Traversable1
import com.github.kotlinz.kotlinz.type.applicative.Apply

/** [Traversable1] instance for [NonEmptyList]. */
interface NonEmptyListTraversable1: Traversable1<NonEmptyList.T>, NonEmptyListTraversable, NonEmptyListFoldable1 {
  /** Calls `f` from right to left and sequences the returned effects from left to right. */
  override fun <G, A, B> traverse1(apply: Apply<G>, f: (A) -> K1<G, B>, v: K1<NonEmptyList.T, A>): K1<G, K1<NonEmptyList.T, B>> =
    traverseNonEmptyList(apply, f, NonEmptyList.narrow(v))
}

internal fun <G, A, B> traverseNonEmptyList(
  apply: Apply<G>,
  f: (A) -> K1<G, B>,
  list: NonEmptyList<A>,
): K1<G, K1<NonEmptyList.T, B>> {
  val tail = list.tail
  if (tail.isEmpty()) return apply.fmap({ nonEmptyListOf(it) }, f(list.head))

  apply.traverseWriter<G, A, B, K1<NonEmptyList.T, B>>(f, reverse = true) { transform ->
    val mapped = tail.asReversed().map(transform)
    NonEmptyList(transform(list.head), mapped.asReversed())
  }?.let { return it }

  val last = apply.fmap({ Chain.one(it) }, f(tail.last()))
  val suffix = tail.subList(0, tail.lastIndex).foldRight(last) { a, acc ->
    apply.ap(apply.fmap({ b: B -> { rest: Chain<B> -> rest.prepend(b) } }, f(a)), acc)
  }
  return apply.ap(apply.fmap({ b: B -> { rest: Chain<B> -> NonEmptyList(b, rest.toList()) } }, f(list.head)), suffix)
}
