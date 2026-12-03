package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.ConstApplicative
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.type.applicative.Applicative

/** A focus on zero or more values, each tagged with its zero-based position in the source list. */
interface IndexedTraversal<S, T, A, B> {
  /** Runs [f] on every indexed focus in list order and combines the effects using [applicative]. */
  fun <G> traverseOf(applicative: Applicative<G>, f: (Int, A) -> K1<G, B>, s: S): K1<G, T>

  /** Collects the index and value of every focus in list order. */
  fun getAll(s: S): List<Pair<Int, A>> =
    Const.narrow(traverseOf(ConstApplicative.from(Chain.monoid<Pair<Int, A>>()), { index, value ->
      Const(Chain.one(index to value))
    }, s)).value.toList()

  /** Modifies every focus using its index and value. */
  fun modify(f: (Int, A) -> B): (S) -> T = { s ->
    Identity.narrow(traverseOf(object : IdentityMonad {}, { index, value -> Identity(f(index, value)) }, s)).value
  }

  companion object {
    /** Focuses on every element of a [List] with its zero-based index. */
    fun <A, B> list(): IndexedTraversal<List<A>, List<B>, A, B> =
      object : IndexedTraversal<List<A>, List<B>, A, B> {
        override fun <G> traverseOf(applicative: Applicative<G>, f: (Int, A) -> K1<G, B>, s: List<A>): K1<G, List<B>> =
          applicative.fmap({ Chain.narrow(it).toList() }, Chain.sequence(applicative, Chain.fromList(s.mapIndexed(f))))
      }

    /** Focuses on every element of a [ListK] with its zero-based index. */
    fun <A, B> listK(): IndexedTraversal<ListK<A>, ListK<B>, A, B> =
      Iso({ list: ListK<A> -> list.value }, { list: List<B> -> ListK(list) }) andThen list()
  }
}

/** Focuses through this lens before visiting [other]'s indexed foci. */
infix fun <S, T, A, B, C, D> Lens<S, T, A, B>.andThen(other: IndexedTraversal<A, B, C, D>): IndexedTraversal<S, T, C, D> =
  object : IndexedTraversal<S, T, C, D> {
    override fun <G> traverseOf(applicative: Applicative<G>, f: (Int, C) -> K1<G, D>, s: S): K1<G, T> =
      this@andThen.traverseOf(applicative, { other.traverseOf(applicative, f, it) }, s)
  }

/** Focuses through [other] at every indexed focus, retaining its list position. */
infix fun <S, T, A, B, C, D> IndexedTraversal<S, T, A, B>.andThen(other: Lens<A, B, C, D>): IndexedTraversal<S, T, C, D> =
  object : IndexedTraversal<S, T, C, D> {
    override fun <G> traverseOf(applicative: Applicative<G>, f: (Int, C) -> K1<G, D>, s: S): K1<G, T> =
      this@andThen.traverseOf(applicative, { index, a -> other.traverseOf(applicative, { f(index, it) }, a) }, s)
  }
