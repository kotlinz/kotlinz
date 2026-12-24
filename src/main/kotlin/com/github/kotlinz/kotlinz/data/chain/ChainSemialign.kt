package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.type.align.Semialign

/** Semialign instance for [Chain]; the result is as long as the longer chain. */
interface ChainSemialign: Semialign<Chain.T>, ChainFunctor {
  override fun <A, B, C> alignWith(f: (Ior<A, B>) -> C, a: K1<Chain.T, A>, b: K1<Chain.T, B>): Chain<C> {
    val left = Chain.narrow(a)
    val right = Chain.narrow(b)
    val leftIterator = left.iterator()
    val rightIterator = right.iterator()
    return Chain.fromList(List(maxOf(left.size, right.size)) { index ->
      f(when {
        index >= right.size -> Ior.left(leftIterator.next())
        index >= left.size -> Ior.right(rightIterator.next())
        else -> Ior.both(leftIterator.next(), rightIterator.next())
      })
    })
  }

  override fun <A, B> align(a: K1<Chain.T, A>, b: K1<Chain.T, B>): Chain<Ior<A, B>> =
    combineSegments(Chain.narrow(a), Chain.narrow(b), keepSuffix = true) { left, right ->
      alignWith({ it }, left, right)
    }
}
