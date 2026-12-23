package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.K1

internal abstract class StateFxScope<T, S>(private var state: S) : MonadScope<T> {
  fun <A> run(block: suspend MonadScope<T>.() -> A): Pair<A, S> = Pair(runFx(block), state)

  final override suspend fun <A> K1<T, A>.bind(): A {
    val (value, nextState) = transition(this)(state)
    state = nextState
    return value
  }

  protected abstract fun <A> transition(value: K1<T, A>): (S) -> Pair<A, S>
}
