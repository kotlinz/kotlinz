package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.validated.accumulateValidationErrors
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
): K1<G, K1<NonEmptyList.T, B>> = apply.accumulateValidationErrors(prepend = true) { instance ->
  val tail = list.tail
  if (tail.isEmpty()) return@accumulateValidationErrors instance.fmap({ nonEmptyListOf(it) }, f(list.head))

  val last = instance.fmap({ Chain.one(it) }, f(tail.last()))
  val suffix = tail.subList(0, tail.lastIndex).foldRight(last) { a, acc ->
    instance.ap(instance.fmap({ b: B -> { rest: Chain<B> -> rest.prepend(b) } }, f(a)), acc)
  }
  instance.ap(instance.fmap({ b: B -> { rest: Chain<B> -> NonEmptyList(b, rest.toList()) } }, f(list.head)), suffix)
}
