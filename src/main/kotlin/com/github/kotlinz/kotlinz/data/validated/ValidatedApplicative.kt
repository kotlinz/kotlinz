package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Semigroup

/**
 * Applicative instance for [Validated] that accumulates errors with the Semigroup [E].
 * Requires the Semigroup class via [type].
 */
interface ValidatedApplicative<E: Semigroup<*, E>>: Applicative<K1<Validated.T, E>>, ValidatedFunctor<E> {
  val type: Class<E>

  override fun <A> pure(v: A): Validated<E, A> = Validated.Valid(v)

  override fun <A, B> ap(f: K1<K1<Validated.T, E>, (A) -> B>, v: K1<K1<Validated.T, E>, A>): Validated<E, B> =
    applyValidated(f, v) { a, b -> SemigroupOf.from(type).combine(a, b) }
}

internal val ValidatedApplicative<*>.reductionClass: Class<*>?
  get() = if (javaClass.hasCustomValidation()) null else type

// Kotlin emits bridge methods for inherited defaults. Check their parents for actual overrides.
private fun Class<*>.hasCustomValidation(): Boolean {
  if (this == ValidatedApplicative::class.java || this == ValidatedFunctor::class.java) return false
  return declaredMethods.any {
    !it.isBridge && (it.name == "ap" || it.name == "pure" || it.name == "fmap")
  } || superclass?.hasCustomValidation() == true || interfaces.any { it.hasCustomValidation() }
}

internal fun <E, A, B> ValidatedFunctor<E>.applyValidated(
  f: K1<K1<Validated.T, E>, (A) -> B>,
  v: K1<K1<Validated.T, E>, A>,
  combine: (E, E) -> E
): Validated<E, B> {
  val validated = Validated.narrow(v)
  return when (val function = Validated.narrow(f)) {
    is Validated.Valid -> fmap(function.value, validated)
    is Validated.Invalid -> when (validated) {
      is Validated.Valid -> Validated.Invalid(function.error)
      is Validated.Invalid -> Validated.Invalid(combine(function.error, validated.error))
    }
  }
}
