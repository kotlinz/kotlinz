package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** Applicative instance for [IO]; the function effect runs before the argument effect. */
interface IOApplicative: Applicative<IO.T> {
  override fun <A> pure(v: A): IO<A> = IO { v }

  override fun <A, B> ap(f: K1<IO.T, (A) -> B>, v: K1<IO.T, A>): IO<B> {
    return IO(IOStep.Bind(f) { function -> IO.narrow(v) fmap function })
  }
}
