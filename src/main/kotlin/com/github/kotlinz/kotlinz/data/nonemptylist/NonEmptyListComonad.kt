package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Comonad
import java.io.Serializable
import java.util.RandomAccess

/** Comonad instance for [NonEmptyList]; [duplicate] yields the non-empty suffixes. */
interface NonEmptyListComonad: Comonad<NonEmptyList.T>, NonEmptyListCopointed, NonEmptyListFunctor {
  override fun <A> duplicate(v: K1<NonEmptyList.T, A>): NonEmptyList<K1<NonEmptyList.T, A>> {
    val list = NonEmptyList.narrow(v)
    val snapshot = ArrayList(list.tail)
    val suffixes = snapshot.indices.map { NonEmptyList(snapshot[it], suffixTail(snapshot, it + 1)) }
    return NonEmptyList(list, suffixes)
  }

  override fun <A, B> extend(f: (K1<NonEmptyList.T, A>) -> B, v: K1<NonEmptyList.T, A>): NonEmptyList<B> {
    return NonEmptyList.narrow(fmap(f, duplicate(v)))
  }
}

private fun <A> suffixTail(snapshot: List<A>, start: Int): List<A> = when (snapshot.size - start) {
  0 -> emptyList()
  1 -> listOf(snapshot[start])
  else -> SuffixTail(snapshot.subList(start, snapshot.size))
}

private class SuffixTail<A>(view: List<A>): AbstractMutableList<A>(), RandomAccess, Serializable {
  private var elements = view
  private var mutableElements: MutableList<A>? = null

  override val size: Int get() = elements.size

  override fun get(index: Int): A = elements[index]

  override fun set(index: Int, element: A): A = detach().set(index, element)

  override fun add(index: Int, element: A) {
    detach().add(index, element)
    modCount++
  }

  override fun removeAt(index: Int): A = detach().removeAt(index).also { modCount++ }

  override fun removeRange(fromIndex: Int, toIndex: Int) {
    if (fromIndex == toIndex) return
    detach().subList(fromIndex, toIndex).clear()
    modCount++
  }

  private fun writeReplace(): Any = ArrayList(elements)

  private fun detach(): MutableList<A> = mutableElements ?: ArrayList(elements).also {
    elements = it
    mutableElements = it
  }
}
