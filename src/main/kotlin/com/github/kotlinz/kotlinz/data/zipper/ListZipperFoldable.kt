package com.github.kotlinz.kotlinz.data.zipper

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [ListZipper], visiting every element in list order. */
interface ListZipperFoldable: Foldable<ListZipper.T> {
  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListZipper.T, A>): B {
    val (lefts, focus, rights) = ListZipper.narrow(v)
    val left = lefts.fold(initial, f)
    return rights.fold(f(left, focus), f)
  }

  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<ListZipper.T, A>): B {
    val (lefts, focus, rights) = ListZipper.narrow(v)
    val right = rights.foldRight(initial, f)
    return lefts.foldRight(f(focus, right), f)
  }

  override fun <A> toList(v: K1<ListZipper.T, A>): List<A> = ListZipper.narrow(v).toList()
  override fun <A> length(v: K1<ListZipper.T, A>): Int = ListZipper.narrow(v).size
}
