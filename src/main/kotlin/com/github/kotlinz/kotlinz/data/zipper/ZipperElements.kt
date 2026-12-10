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

  companion object {
    fun <A> from(values: List<A>): ZipperElements<A> = ZipperElements(ArrayList(values), null)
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
