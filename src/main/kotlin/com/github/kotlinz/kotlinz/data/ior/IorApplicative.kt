package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Semigroup

/** Applicative instance for [Ior]; requires a Semigroup class [type] to accumulate left values. */
interface IorApplicative<S: Semigroup<*, S>>: IorApplicativeOf<S> {
  /** Semigroup class used to combine left values. */
  val type: Class<S>
  override val semigroup: SemigroupOf<S> get() = SemigroupOf.from(type)
}

/** Applicative instance that combines left values with [semigroup]. */
interface IorApplicativeOf<S>: Applicative<K1<Ior.T, S>> {
  val semigroup: SemigroupOf<S>

  override fun <A> pure(v: A): Ior<S, A> = Ior.Right(v)

  override fun <A, B> ap(f: K1<K1<Ior.T, S>, (A) -> B>, v: K1<K1<Ior.T, S>, A>): Ior<S, B> {
    return when (val iorf = Ior.narrow(f)) {
      is Ior.Left -> Ior.Left(iorf.value)
      is Ior.Right -> Ior.narrow(fmap(iorf.value, v))
      is Ior.Both -> prependLeft(iorf.left, Ior.narrow(fmap(iorf.right, v)))
    }
  }

  /** Combines [s] in front of the left value of [v], turning a [Ior.Right] into [Ior.Both]. */
  fun <A> prependLeft(s: S, v: Ior<S, A>): Ior<S, A> = v.prependLeft(semigroup, s)
}

/** Places [prefix] before any existing left value, retaining the right value if present. */
fun <A, B> Ior<A, B>.prependLeft(semigroup: SemigroupOf<A>, prefix: A): Ior<A, B> = when (this) {
  is Ior.Left -> Ior.Left(semigroup.combine(prefix, value))
  is Ior.Right -> Ior.Both(prefix, value)
  is Ior.Both -> Ior.Both(semigroup.combine(prefix, left), right)
}
