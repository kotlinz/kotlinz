package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.type.align.Semialign

/** Semialign instance for [ListK]; the result is as long as the longer list. */
interface ListKSemialign: Semialign<ListK.T>, ListKFunctor {
  override fun <A, B, C> alignWith(f: (Ior<A, B>) -> C, a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<C> {
    // Snapshot the inputs before callbacks can mutate the underlying lists.
    val left = ListK.narrow(a).value.iterator().asSequence().toList()
    val right = ListK.narrow(b).value.iterator().asSequence().toList()
    return ListK(alignListsWith(left, right, f))
  }

  override fun <A, B> align(a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<Ior<A, B>> = ListK.narrow(super.align(a, b))
}

/** Pairs up [xs] and [ys] in order, keeping the leftover elements of the longer list. */
internal fun <A, B> alignLists(xs: List<A>, ys: List<B>): List<Ior<A, B>> =
  alignListsWith(xs, ys) { it }

private inline fun <A, B, C> alignListsWith(xs: List<A>, ys: List<B>, f: (Ior<A, B>) -> C): List<C> =
  buildList(maxOf(xs.size, ys.size)) {
    val left = xs.iterator()
    val right = ys.iterator()
    while (left.hasNext() && right.hasNext()) add(f(Ior.both(left.next(), right.next())))
    for (value in left) add(f(Ior.left(value)))
    for (value in right) add(f(Ior.right(value)))
  }
