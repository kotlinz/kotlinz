package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.traverseIor
import com.github.kotlinz.kotlinz.data.writer.traverseWriter
import com.github.kotlinz.kotlinz.type.Foldable
import com.github.kotlinz.kotlinz.type.Traversable
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Traversable instance for [Chain]. */
interface ChainTraversable: Traversable<Chain.T>, ChainFunctor, ChainFoldable {
  override fun <G, A, B> traverse(applicative: Applicative<G>, f: (A) -> K1<G, B>, v: K1<Chain.T, A>): K1<G, K1<Chain.T, B>> =
    applicative.fmap({ it }, traverseToChain(applicative, f, v))
}

internal fun <T, G, A, B> Foldable<T>.traverseToChain(
  applicative: Applicative<G>,
  f: (A) -> K1<G, B>,
  v: K1<T, A>
): K1<G, Chain<B>> {
  val initial = applicative.pure(Chain.empty<B>())
  traverseWriter(applicative, initial, f, v)?.let { return it }
  traverseIor(applicative, f, v)?.let { return it }
  return foldr(initial, { a, acc ->
    applicative.ap(applicative.fmap({ b: B -> { suffix: Chain<B> -> suffix.prepend(b) } }, f(a)), acc)
  }, v)
}
