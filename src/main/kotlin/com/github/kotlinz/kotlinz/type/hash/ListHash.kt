package com.github.kotlinz.kotlinz.type.hash

import com.github.kotlinz.kotlinz.type.eq.Eq
import com.github.kotlinz.kotlinz.type.eq.ListEq

/** [Hash] instance for [List]: combines the element hashes of [hashA] in order. */
interface ListHash<A>: Hash<List<A>>, ListEq<A> {
  val hashA: Hash<A>
  override val eqA: Eq<A> get() = hashA

  override fun hash(a: List<A>): Int = hashA.hashElements(a)
}

internal fun <A> Hash<A>.hashElements(elements: List<A>, initial: Int = 1): Int =
  elements.fold(initial) { acc, element -> 31 * acc + hash(element) }
