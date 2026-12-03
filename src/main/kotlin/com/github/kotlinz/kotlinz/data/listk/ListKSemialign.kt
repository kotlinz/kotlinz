package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.type.align.Semialign

/** Semialign instance for [ListK]; the result is as long as the longer list. */
interface ListKSemialign: Semialign<ListK.T>, ListKFunctor {
  override fun <A, B, C> alignWith(f: (Ior<A, B>) -> C, a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<C> =
    ListK(alignLists(ListK.narrow(a).value, ListK.narrow(b).value, f))

  override fun <A, B> align(a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<Ior<A, B>> = ListK.narrow(super.align(a, b))
}

internal fun <A, B> alignLists(xs: List<A>, ys: List<B>): List<Ior<A, B>> =
  alignLists(xs, ys) { it }

/** Pairs up [xs] and [ys] in order, transforming each pair or leftover element with [f]. */
private fun <A, B, C> alignLists(xs: List<A>, ys: List<B>, f: (Ior<A, B>) -> C): List<C> =
  buildList(maxOf(xs.size, ys.size)) {
    val left = xs.iterator()
    val right = ys.iterator()
    while (left.hasNext() && right.hasNext()) add(f(Ior.both(left.next(), right.next())))
    for (value in left) add(f(Ior.left(value)))
    for (value in right) add(f(Ior.right(value)))
  }
