package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [NonEmptyList]. */
interface NonEmptyListFoldable: Foldable<NonEmptyList.T> {
  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<NonEmptyList.T, A>): B {
    val (head, tail) = NonEmptyList.narrow(v)
    return tail.fold(f(initial, head), f)
  }

  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<NonEmptyList.T, A>): B {
    val (head, tail) = NonEmptyList.narrow(v)
    val iterator = tail.listIterator(tail.size)
    var acc = initial
    while (iterator.hasPrevious()) {
      acc = f(iterator.previous(), acc)
    }
    return f(head, acc)
  }

  override fun <A> toList(v: K1<NonEmptyList.T, A>): List<A> = NonEmptyList.narrow(v).toList()
  override fun <A> length(v: K1<NonEmptyList.T, A>): Int = 1 + NonEmptyList.narrow(v).tail.size
  override fun <A> isEmpty(v: K1<NonEmptyList.T, A>): Boolean = false
}
