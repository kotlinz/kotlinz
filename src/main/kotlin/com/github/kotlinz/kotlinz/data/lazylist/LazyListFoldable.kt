package com.github.kotlinz.kotlinz.data.lazylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [LazyList]; full folds terminate only for finite lists. */
interface LazyListFoldable: Foldable<LazyList.T> {
  /** Forces only the first cell. */
  override fun <A> firstOrNone(v: K1<LazyList.T, A>): Maybe<A> = LazyList.narrow(v).head()
  /** Forces cells only through the first successful result. */
  override fun <A, B> firstMap(v: K1<LazyList.T, A>, f: (A) -> Maybe<B>): Maybe<B> =
    LazyList.narrow(v).asSequence().map(f).firstOrNull { it is Maybe.Just } ?: Maybe.None()

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<LazyList.T, A>): B = LazyList.narrow(v).asSequence().fold(initial, f)
  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<LazyList.T, A>): B = toList(v).foldRight(initial, f)
  override fun <A> toList(v: K1<LazyList.T, A>): List<A> = LazyList.narrow(v).asSequence().toList()
  /** Forces only the first cell. */
  override fun <A> isEmpty(v: K1<LazyList.T, A>): Boolean = LazyList.narrow(v).isEmpty()
}
