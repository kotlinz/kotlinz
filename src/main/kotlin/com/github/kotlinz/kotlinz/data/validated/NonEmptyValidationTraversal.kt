package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoidof.concatenationReduction
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Apply

/** Runs a linear fold, buffering errors only when two invalid operands meet. */
@Suppress("UNCHECKED_CAST")
internal inline fun <G, R> Apply<G>.accumulateValidationErrors(
  prepend: Boolean,
  traverse: (Apply<G>) -> K1<G, R>
): K1<G, R> {
  val reduction = concatenationReduction(validationErrorClass() as Class<Any>?) ?: return traverse(this)
  val errors = ArrayDeque<Any>()
  val collecting = ValidatedApplicativeOf(SemigroupOf<Any> { left, right ->
    // After the first combination one operand represents the errors already buffered.
    val first = errors.isEmpty()
    if (first || prepend) errors.addFirst(left.snapshot())
    if (first || !prepend) errors.addLast(right.snapshot())
    left
  })
  val result = traverse(collecting as Apply<G>)
  if (errors.isEmpty()) return result
  return Validated.Invalid<Any, R>(reduction.reduce(errors::forEach)) as K1<G, R>
}

private fun Any.snapshot(): Any = if (this is ListMonoid) ListMonoid(value.toList()) else this

private fun Apply<*>.validationErrorClass(): Class<*>? = when (this) {
  is ValidatedApplicativeOf<*> -> semigroup.reductionClass
  is ValidatedSelectiveOf<*> -> applicative.semigroup.reductionClass
  is ValidatedApplicative<*> -> if (usesDefaultValidation()) type else null
  else -> null
}

// Keep custom implementations on the original Apply path, ignoring Kotlin forwarding bridges.
private fun ValidatedApplicative<*>.usesDefaultValidation() = javaClass.methods.all {
  it.isBridge || when (it.name) {
    "ap" -> it.declaringClass == ValidatedApplicative::class.java
    "fmap" -> it.declaringClass == ValidatedFunctor::class.java
    else -> true
  }
}
