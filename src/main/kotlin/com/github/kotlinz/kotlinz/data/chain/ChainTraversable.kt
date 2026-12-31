package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.validated.Validated
import com.github.kotlinz.kotlinz.data.validated.ValidatedApplicative
import com.github.kotlinz.kotlinz.data.validated.ValidatedApplicativeOf
import com.github.kotlinz.kotlinz.data.validated.reductionClass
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
  val errorType = when (applicative) {
    is ValidatedApplicative<*> -> applicative.reductionClass
    is ValidatedApplicativeOf<*> -> applicative.reductionClass
    else -> null
  }
  return when (errorType) {
    ListMonoid::class.java -> traverseValidated(v, f) { errors: List<ListMonoid> -> ListMonoid(errors.flatMap { it.value }) }
    StringMonoid::class.java -> traverseValidated(v, f) { errors: List<StringMonoid> -> StringMonoid(errors.joinToString("") { it.value }) }
    else -> foldr(applicative.pure(Chain.empty<B>()), { a, acc ->
      applicative.ap(applicative.fmap({ b: B -> { suffix: Chain<B> -> suffix.prepend(b) } }, f(a)), acc)
    }, v)
  }
}

// The applicative and its reduction class identify G as K1<Validated.T, E>.
@Suppress("UNCHECKED_CAST")
private fun <T, G, A, B, E> Foldable<T>.traverseValidated(
  v: K1<T, A>,
  f: (A) -> K1<G, B>,
  combine: (List<E>) -> E
): K1<G, Chain<B>> {
  val errors = ArrayDeque<E>()
  val empty = Chain.empty<B>()
  val values = foldr(empty, { a, suffix ->
    when (val result = f(a) as Validated<E, B>) {
      is Validated.Valid -> if (errors.isEmpty()) suffix.prepend(result.value) else suffix
      is Validated.Invalid -> {
        errors.addFirst(result.error)
        empty
      }
    }
  }, v)
  val result: Validated<E, Chain<B>> = when (errors.size) {
    0 -> Validated.Valid(values)
    1 -> Validated.Invalid(errors.first())
    else -> Validated.Invalid(combine(errors))
  }
  return result as K1<G, Chain<B>>
}
