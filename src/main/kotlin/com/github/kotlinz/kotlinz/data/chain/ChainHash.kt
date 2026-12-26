package com.github.kotlinz.kotlinz.data.chain

internal fun <A> ChainNode<A>.listHashCode(): Int =
  foldMemoized(
    empty = SegmentHash(1, 0),
    single = { SegmentHash(31, it.hashCode()) },
    segment = { it.segmentHash() },
    combine = SegmentHash::plus,
  ).applyTo(1)

// A segment transforms an incoming list hash h into h * 31^size + contribution.
private class SegmentHash(val multiplier: Int, val contribution: Int) {
  fun applyTo(hash: Int): Int = hash * multiplier + contribution

  operator fun plus(right: SegmentHash): SegmentHash =
    SegmentHash(multiplier * right.multiplier, right.applyTo(contribution))
}

private fun Iterator<*>.segmentHash(): SegmentHash {
  var multiplier = 1
  var contribution = 0
  for (element in this) {
    multiplier *= 31
    contribution = 31 * contribution + element.hashCode()
  }
  return SegmentHash(multiplier, contribution)
}
