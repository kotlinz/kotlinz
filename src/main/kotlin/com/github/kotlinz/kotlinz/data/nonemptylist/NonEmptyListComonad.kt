package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Comonad
import java.util.Collections

/** Comonad instance for [NonEmptyList]; [duplicate] yields the non-empty suffixes. */
interface NonEmptyListComonad: Comonad<NonEmptyList.T>, NonEmptyListCopointed, NonEmptyListFunctor {
  override fun <A> duplicate(v: K1<NonEmptyList.T, A>): NonEmptyList<K1<NonEmptyList.T, A>> {
    val list = NonEmptyList.narrow(v)
    val snapshot = Collections.unmodifiableList(ArrayList(list.tail))
    val suffixes = snapshot.indices.map { NonEmptyList(snapshot[it], snapshot.subList(it + 1, snapshot.size)) }
    return NonEmptyList(list, suffixes)
  }

  override fun <A, B> extend(f: (K1<NonEmptyList.T, A>) -> B, v: K1<NonEmptyList.T, A>): NonEmptyList<B> {
    return NonEmptyList.narrow(fmap(f, duplicate(v)))
  }
}
