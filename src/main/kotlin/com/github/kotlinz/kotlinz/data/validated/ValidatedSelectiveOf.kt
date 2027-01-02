package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Selective

/** Selective instance for [Validated] that uses [semigroup] to accumulate errors in [ap]. */
class ValidatedSelectiveOf<E>(semigroup: SemigroupOf<E>): Selective<K1<Validated.T, E>>, ValidatedFunctor<E> {
  internal val applicative = ValidatedApplicativeOf(semigroup)

  override fun <A> pure(v: A): Validated<E, A> = applicative.pure(v)

  override fun <A, B> ap(f: K1<K1<Validated.T, E>, (A) -> B>, v: K1<K1<Validated.T, E>, A>): Validated<E, B> =
    applicative.ap(f, v)

  override fun <A, B> select(fab: K1<K1<Validated.T, E>, Either<A, B>>, fn: K1<K1<Validated.T, E>, (A) -> B>): Validated<E, B> =
    selectValidated(fab, fn)
}
