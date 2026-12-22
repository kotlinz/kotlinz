package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad

/** Monad instance for [IO]; bind chains are interpreted iteratively. */
interface IOMonad: Monad<IO.T>, IOApplicative, IOFunctor {
  override fun <A> join(v: K1<IO.T, K1<IO.T, A>>): IO<A> {
    return bind({ it }, v)
  }

  override fun <A, B> bind(f: (A) -> K1<IO.T, B>, v: K1<IO.T, A>): IO<B> {
    return IO(IOStep.Bind(v, f))
  }
}
