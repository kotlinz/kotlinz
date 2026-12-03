package com.github.kotlinz.kotlinz.data.compose

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** ApplicativeOps instance for [Compose]. */
interface ComposeApplicativeOps<F, G>: ApplicativeOps<K2<Compose.T, F, G>>, ComposeApplicative<F, G> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K2<Compose.T, F, G>, A>) -> Compose<F, G, B> {
    val lifted = super.liftA(f)
    return { a -> Compose.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K2<Compose.T, F, G>, A>, K1<K2<Compose.T, F, G>, B>) -> Compose<F, G, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Compose.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K2<Compose.T, F, G>, A>, K1<K2<Compose.T, F, G>, B>, K1<K2<Compose.T, F, G>, C>) -> Compose<F, G, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Compose.narrow(lifted(a, b, c)) }
  }
}
