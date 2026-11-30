package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.type.Traversable
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Traversable instance for [ListK]. */
interface ListKTraversable: Traversable<ListK.T>, ListKFunctor, ListKFoldable {
  override fun <G, A, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>, v: K1<ListK.T, A>): K1<G, K1<ListK.T, B>> {
    val result = foldr(applicative.pure(Chain.empty<B>()), { a, acc ->
      applicative.ap(applicative.fmap({ b: B -> { suffix: Chain<B> -> suffix.prepend(b) } }, f(a)), acc)
    }, v)
    return applicative.fmap<Chain<B>, K1<ListK.T, B>>({ ListK(it.toList()) }, result)
  }
}
