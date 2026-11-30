package com.github.kotlinz.kotlinz.type.eq

/** [Eq] instance for [List]: equal sizes and pairwise equivalent elements under [eqA]. */
interface ListEq<A>: Eq<List<A>> {
  val eqA: Eq<A>

  override fun eqv(a: List<A>, b: List<A>): Boolean {
    if (a.size != b.size) return false

    val left = a.iterator()
    val right = b.iterator()
    while (left.hasNext()) {
      if (!eqA.eqv(left.next(), right.next())) return false
    }
    return true
  }
}
