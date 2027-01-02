package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.const.traverseConst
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
  traverseConst(applicative, initial, f, v)?.let { return it }
  traverseWriter(applicative, initial, f, v)?.let { return it }
  traverseIor(applicative, f, v)?.let { return it }
  return foldr(initial, { a, acc ->
    applicative.ap(applicative.fmap({ b: B -> { suffix: Chain<B> -> suffix.prepend(b) } }, f(a)), acc)
  }, v)
}

// Class-backed instances are open interfaces. Keep overrides on the ordinary applicative path.
internal fun Applicative<*>.usesTraversalDefaults(applicative: Class<*>, functor: Class<*>): Boolean =
  javaClass.methods.all {
    // Kotlin also emits forwarding bridges for inherited interface methods.
    it.isBridge || when (it.name) {
      "pure", "ap" -> it.declaringClass == applicative
      "fmap" -> it.declaringClass == functor
      else -> true
    }
  }
