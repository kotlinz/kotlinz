package com.github.kotlinz.kotlinz.data.reader

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.ApplicativeOps

/** ApplicativeOps (liftA family) for [Reader]. */
interface ReaderApplicativeOps<S>: ApplicativeOps<K1<Reader.T, S>>, ReaderMonad<S> {
  override fun <A, B> liftA(f: (A) -> B): (K1<K1<Reader.T, S>, A>) -> Reader<S, B> {
    val lifted = super.liftA(f)
    return { a -> Reader.narrow(lifted(a)) }
  }

  override fun <A, B, C> liftA2(f: (A, B) -> C): (K1<K1<Reader.T, S>, A>, K1<K1<Reader.T, S>, B>) -> Reader<S, C> {
    val lifted = super.liftA2(f)
    return { a, b -> Reader.narrow(lifted(a, b)) }
  }

  override fun <A, B, C, D> liftA3(f: (A, B, C) -> D): (K1<K1<Reader.T, S>, A>, K1<K1<Reader.T, S>, B>, K1<K1<Reader.T, S>, C>) -> Reader<S, D> {
    val lifted = super.liftA3(f)
    return { a, b, c -> Reader.narrow(lifted(a, b, c)) }
  }
}
