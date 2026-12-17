package com.github.kotlinz.kotlinz.data.zipper

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [ListZipper], visiting every element in list order. */
interface ListZipperFoldable: Foldable<ListZipper.T> {
  override fun <A> firstOrNone(v: K1<ListZipper.T, A>): Maybe<A> {
    val zipper = ListZipper.narrow(v)
    return Maybe.Just(if (zipper.lefts.isEmpty()) zipper.focus else zipper.lefts.first())
  }

  override fun <A, B> firstMap(v: K1<ListZipper.T, A>, f: (A) -> Maybe<B>): Maybe<B> =
    ListZipper.narrow(v).firstMap(f)

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListZipper.T, A>): B =
    ListZipper.narrow(v).foldl(initial, f)

  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<ListZipper.T, A>): B =
    ListZipper.narrow(v).foldr(initial, f)

  override fun <A> toList(v: K1<ListZipper.T, A>): List<A> = ListZipper.narrow(v).toList()
  override fun <A> length(v: K1<ListZipper.T, A>): Int = ListZipper.narrow(v).size
  override fun <A> isEmpty(v: K1<ListZipper.T, A>): Boolean = false
}
