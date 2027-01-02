package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Applicative instance for [ListK] with cartesian-product semantics. */
interface ListKApplicative: Applicative<ListK.T>, ListKFunctor {
  override fun <A> pure(v: A): ListK<A> = ListK(listOf(v))

  override fun <A, B> ap(f: K1<ListK.T, (A) -> B>, v: K1<ListK.T, A>): ListK<B> {
    val values = ListK.narrow(v).value
    if (values.isEmpty()) return ListK.empty()

    val functions = ListK.narrow(f).value
    val product = ArrayList<B>()
    functions.forEach { function -> values.mapTo(product, function) }
    return ListK.fromOwnedBuffer(product)
  }
}
