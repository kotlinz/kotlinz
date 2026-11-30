package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Monad instance for [NonEmptyList]; [join] concatenates the inner lists. */
interface NonEmptyListMonad: Monad<NonEmptyList.T>, NonEmptyListApplicative, NonEmptyListFunctor {
  override fun <A> join(v: K1<NonEmptyList.T, K1<NonEmptyList.T, A>>): NonEmptyList<A> {
    val list = NonEmptyList.narrow(v)
    val first = NonEmptyList.narrow(list.head)
    if (list.tail.isEmpty()) return first
    return NonEmptyList(first.head, buildList {
      addAll(first.tail)
      list.tail.forEach {
        val inner = NonEmptyList.narrow(it)
        add(inner.head)
        addAll(inner.tail)
      }
    })
  }

  override fun <A, B> bind(f: (A) -> K1<NonEmptyList.T, B>, v: K1<NonEmptyList.T, A>): NonEmptyList<B> {
    return NonEmptyList.narrow(super.bind(f, v))
  }
}
