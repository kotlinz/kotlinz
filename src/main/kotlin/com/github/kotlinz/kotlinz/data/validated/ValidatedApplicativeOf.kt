package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative instance for [Validated] that combines errors using [semigroup]. */
class ValidatedApplicativeOf<E>(private val semigroup: SemigroupOf<E>): ApplicativeOps<K1<Validated.T, E>>, ValidatedFunctor<E> {
  internal val reductionClass get() = semigroup.reductionClass

  override fun <A> pure(v: A): Validated<E, A> = Validated.Valid(v)

  override fun <A, B> ap(f: K1<K1<Validated.T, E>, (A) -> B>, v: K1<K1<Validated.T, E>, A>): Validated<E, B> =
    applyValidated(f, v, semigroup.combine)
}
