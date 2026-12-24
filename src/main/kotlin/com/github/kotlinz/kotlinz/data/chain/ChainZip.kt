package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.align.Zip

/** Zip instance for [Chain]; the result is as long as the shorter chain. */
interface ChainZip: Zip<Chain.T>, ChainSemialign {
  override fun <A, B, C> zipWith(f: (A, B) -> C, a: K1<Chain.T, A>, b: K1<Chain.T, B>): Chain<C> {
    val left = Chain.narrow(a)
    val right = Chain.narrow(b)
    val size = minOf(left.size, right.size)
    if (size == 0) return Chain.empty()

    val leftIterator = left.iterator()
    val rightIterator = right.iterator()
    return Chain.fromList(List(size) { f(leftIterator.next(), rightIterator.next()) })
  }

  override fun <A, B> zip(a: K1<Chain.T, A>, b: K1<Chain.T, B>): Chain<Pair<A, B>> =
    combineSegments(Chain.narrow(a), Chain.narrow(b), keepSuffix = false) { left, right ->
      zipWith(::Pair, left, right)
    }
}
