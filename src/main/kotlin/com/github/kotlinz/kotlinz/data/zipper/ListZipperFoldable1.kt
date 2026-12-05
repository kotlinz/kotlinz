package com.github.kotlinz.kotlinz.data.zipper

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Foldable1

/** Foldable1 instance for [ListZipper], reducing every element in list order. */
interface ListZipperFoldable1: Foldable1<ListZipper.T>, ListZipperFoldable {
  override fun <A> head(v: K1<ListZipper.T, A>): A {
    val zipper = ListZipper.narrow(v)
    return if (zipper.lefts.isEmpty()) zipper.focus else zipper.lefts[0]
  }

  override fun <A> last(v: K1<ListZipper.T, A>): A {
    val zipper = ListZipper.narrow(v)
    return if (zipper.rights.isEmpty()) zipper.focus else zipper.rights[zipper.rights.lastIndex]
  }
}
