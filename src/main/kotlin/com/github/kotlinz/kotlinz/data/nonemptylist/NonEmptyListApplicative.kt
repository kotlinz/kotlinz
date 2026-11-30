package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Applicative instance for [NonEmptyList] (cartesian product semantics). */
interface NonEmptyListApplicative: Applicative<NonEmptyList.T>, NonEmptyListFunctor {
  override fun <A> pure(v: A): NonEmptyList<A> = NonEmptyList(v, listOf())

  override fun <A, B> ap(f: K1<NonEmptyList.T, (A) -> B>, v: K1<NonEmptyList.T, A>): NonEmptyList<B> {
    val list = NonEmptyList.narrow(v)
    val listf = NonEmptyList.narrow(f)
    val first = NonEmptyList.narrow(fmap(listf.head, list))
    if (listf.tail.isEmpty()) return first
    return NonEmptyList(first.head, buildList {
      addAll(first.tail)
      listf.tail.forEach { g ->
        val mapped = NonEmptyList.narrow(fmap(g, list))
        add(mapped.head)
        addAll(mapped.tail)
      }
    })
  }
}
