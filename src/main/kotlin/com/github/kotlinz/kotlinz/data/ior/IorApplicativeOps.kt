package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps
import com.github.kotlinz.kotlinz.type.group.Semigroup

/** Derived applicative helpers (liftA..liftA3) for [Ior]. */
interface IorApplicativeOps<S: Semigroup<*, S>>: IorApplicativeOpsOf<S>, IorMonad<S>

/** Dictionary-backed ApplicativeOps for [Ior]. */
interface IorApplicativeOpsOf<S>: ApplicativeOps<K1<Ior.T, S>>, IorMonadOf<S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Ior.T, S>, A>) -> Ior<S, B> {
    val lifted = super.liftA(f)
    return { a -> Ior.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Ior.T, S>, A>, K1<K1<Ior.T, S>, B>) -> Ior<S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Ior.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Ior.T, S>, A>, K1<K1<Ior.T, S>, B>, K1<K1<Ior.T, S>, C>) -> Ior<S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Ior.narrow(lifted(a, b, c)) }
  }
}
