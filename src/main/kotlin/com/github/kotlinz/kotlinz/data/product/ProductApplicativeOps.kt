package com.github.kotlinz.kotlinz.data.product

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** ApplicativeOps (liftA family) for [Product]. */
interface ProductApplicativeOps<F, G>: ApplicativeOps<K2<Product.T, F, G>>, ProductApplicative<F, G> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K2<Product.T, F, G>, A>) -> Product<F, G, B> {
    val lifted = super.liftA(f)
    return { a -> Product.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K2<Product.T, F, G>, A>, K1<K2<Product.T, F, G>, B>) -> Product<F, G, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Product.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K2<Product.T, F, G>, A>, K1<K2<Product.T, F, G>, B>, K1<K2<Product.T, F, G>, C>) -> Product<F, G, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Product.narrow(lifted(a, b, c)) }
  }
}
