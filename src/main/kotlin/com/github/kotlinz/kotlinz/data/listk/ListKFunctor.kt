package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Functor

/** Functor instance for [ListK]. */
interface ListKFunctor: Functor<ListK.T> {
  override fun <A, B> fmap(f: (A) -> B, v: K1<ListK.T, A>): ListK<B> {
    val values = ListK.narrow(v).value
    return ListK.fromOwnedBuffer(values.mapTo(ArrayList(values.size), f))
  }
}
