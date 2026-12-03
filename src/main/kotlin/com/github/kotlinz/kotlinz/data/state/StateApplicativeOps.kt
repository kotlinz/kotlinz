package com.github.kotlinz.kotlinz.data.state

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** Applicative lifting helpers for [State]. */
interface StateApplicativeOps<S>: ApplicativeOps<K1<State.T, S>>, StateMonad<S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<State.T, S>, A>) -> State<S, B> {
    val lifted = super.liftA(f)
    return { a -> State.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<State.T, S>, A>, K1<K1<State.T, S>, B>) -> State<S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> State.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<State.T, S>, A>, K1<K1<State.T, S>, B>, K1<K1<State.T, S>, C>) -> State<S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> State.narrow(lifted(a, b, c)) }
  }
}
