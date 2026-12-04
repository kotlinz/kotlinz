package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.type.align.Semialign

/** Semialign instance for [ListK]; the result is as long as the longer list. */
interface ListKSemialign: Semialign<ListK.T>, ListKFunctor {
  override fun <A, B, C> alignWith(f: (Ior<A, B>) -> C, a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<C> {
    // Capture all aligned values before callbacks can modify either input.
    val aligned = alignLists(ListK.narrow(a).value, ListK.narrow(b).value)
    return ListK(aligned.map(f))
  }

  override fun <A, B> align(a: K1<ListK.T, A>, b: K1<ListK.T, B>): ListK<Ior<A, B>> =
    ListK(alignLists(ListK.narrow(a).value, ListK.narrow(b).value))
}

/** Pairs up [xs] and [ys] in order, keeping the leftover elements of the longer list. */
internal fun <A, B> alignLists(xs: List<A>, ys: List<B>): List<Ior<A, B>> =
  buildList(maxOf(xs.size, ys.size)) {
    val left = xs.iterator()
    val right = ys.iterator()
    while (left.hasNext() && right.hasNext()) add(Ior.both(left.next(), right.next()))
    for (value in left) add(Ior.left(value))
    for (value in right) add(Ior.right(value))
  }
