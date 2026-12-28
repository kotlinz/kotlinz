package com.github.kotlinz.kotlinz.data.zipper

/** An immutable array snapshot with focus edits stored in a sparse, balanced tree. */
internal class ZipperElements<A> private constructor(
  private val original: List<A>,
  private val edits: Edit<A>?
) {
  val size: Int get() = original.size

  operator fun get(index: Int): A {
    val edit = find(edits, index, 0, size)
    return if (edit == null) original[index] else edit.value
  }

  fun updated(index: Int, value: A): ZipperElements<A> =
    if (get(index) === value) this else ZipperElements(original, replace(edits, index, 0, size, value))

  fun iterator(from: Int, untilExclusive: Int): Iterator<A> = iterator {
    suspend fun SequenceScope<A>.visit(edit: Edit<A>?, start: Int, end: Int) {
      if (end <= from || start >= untilExclusive) return
      when (edit) {
        null -> (maxOf(start, from) until minOf(end, untilExclusive)).forEach { yield(original[it]) }
        is Leaf -> yield(edit.value)
        is Branch -> {
          val middle = start + (end - start) / 2
          visit(edit.left, start, middle)
          visit(edit.right, middle, end)
        }
      }
    }
    visit(edits, 0, size)
  }

  fun <B> fold(from: Int, untilExclusive: Int, initial: B, reversed: Boolean, f: (B, A) -> B): B =
    if (from == untilExclusive) initial else foldRange(edits, 0, size, from until untilExclusive, initial, reversed, f)

  fun <B : Any> firstNotNullOfOrNull(from: Int, untilExclusive: Int, f: (A) -> B?): B? {
    fun search(edit: Edit<A>?, start: Int, end: Int): B? {
      if (end <= from || start >= untilExclusive) return null
      return when (edit) {
        null -> (maxOf(start, from) until minOf(end, untilExclusive)).firstNotNullOfOrNull { f(original[it]) }
        is Leaf -> f(edit.value)
        is Branch -> {
          val middle = start + (end - start) / 2
          search(edit.left, start, middle) ?: search(edit.right, middle, end)
        }
      }
    }
    return search(edits, 0, size)
  }

  companion object {
    fun <A> from(values: List<A>): ZipperElements<A> = ZipperElements(ArrayList(values), null)
  }

  private fun <B> foldRange(
    edit: Edit<A>?, start: Int, end: Int, range: IntRange, initial: B, reversed: Boolean, f: (B, A) -> B
  ): B {
    if (end <= range.first || start > range.last) return initial
    return when (edit) {
      null -> {
        val indices = maxOf(start, range.first)..minOf(end - 1, range.last)
        val ordered = if (reversed) indices.reversed() else indices
        ordered.fold(initial) { acc, index -> f(acc, original[index]) }
      }
      is Leaf -> f(initial, edit.value)
      is Branch -> {
        val middle = start + (end - start) / 2
        if (reversed) {
          val right = foldRange(edit.right, middle, end, range, initial, reversed, f)
          foldRange(edit.left, start, middle, range, right, reversed, f)
        } else {
          val left = foldRange(edit.left, start, middle, range, initial, reversed, f)
          foldRange(edit.right, middle, end, range, left, reversed, f)
        }
      }
    }
  }

  private tailrec fun find(edit: Edit<A>?, index: Int, start: Int, end: Int): Leaf<A>? =
    when (edit) {
      null -> null
      is Leaf -> edit
      is Branch -> {
        val middle = start + (end - start) / 2
        if (index < middle) find(edit.left, index, start, middle) else find(edit.right, index, middle, end)
      }
    }

  private fun replace(edit: Edit<A>?, index: Int, start: Int, end: Int, value: A): Edit<A> {
    if (end - start == 1) return Leaf(value)
    val branch = edit as? Branch
    val middle = start + (end - start) / 2
    return if (index < middle) {
      Branch(replace(branch?.left, index, start, middle, value), branch?.right)
    } else {
      Branch(branch?.left, replace(branch?.right, index, middle, end, value))
    }
  }

  private sealed interface Edit<A>
  private class Branch<A>(val left: Edit<A>?, val right: Edit<A>?): Edit<A>
  private class Leaf<A>(val value: A): Edit<A>
}
