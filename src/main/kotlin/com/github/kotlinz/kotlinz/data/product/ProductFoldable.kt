package com.github.kotlinz.kotlinz.data.product

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [Product]; visits the elements of `first` before those of `second`. */
interface ProductFoldable<F, G>: Foldable<K2<Product.T, F, G>> {
  val foldableF: Foldable<F>
  val foldableG: Foldable<G>

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<K2<Product.T, F, G>, A>): B {
    val product = Product.narrow(v)
    return foldableG.foldl(foldableF.foldl(initial, f, product.first), f, product.second)
  }

  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<K2<Product.T, F, G>, A>): B {
    val product = Product.narrow(v)
    return foldableF.foldr(foldableG.foldr(initial, f, product.second), f, product.first)
  }

  override fun <A> firstOrNone(v: K1<K2<Product.T, F, G>, A>): Maybe<A> {
    val product = Product.narrow(v)
    val first = foldableF.firstOrNone(product.first)
    return if (first is Maybe.Just) first else foldableG.firstOrNone(product.second)
  }

  override fun <A, B> firstMap(v: K1<K2<Product.T, F, G>, A>, f: (A) -> Maybe<B>): Maybe<B> {
    val product = Product.narrow(v)
    val first = foldableF.firstMap(product.first, f)
    return if (first is Maybe.Just) first else foldableG.firstMap(product.second, f)
  }

  override fun <A> length(v: K1<K2<Product.T, F, G>, A>): Int {
    val product = Product.narrow(v)
    return Math.addExact(foldableF.length(product.first), foldableG.length(product.second))
  }

  override fun <A> isEmpty(v: K1<K2<Product.T, F, G>, A>): Boolean {
    val product = Product.narrow(v)
    return foldableF.isEmpty(product.first) && foldableG.isEmpty(product.second)
  }
}
