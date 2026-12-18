package com.github.kotlinz.kotlinz.data.compose

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.Foldable

/** Foldable instance for [Compose]. Folds the outer layer, then each inner layer. */
interface ComposeFoldable<F, G>: Foldable<K2<Compose.T, F, G>> {
  /** Foldable of the outer layer. */
  val foldableF: Foldable<F>
  /** Foldable of the inner layer. */
  val foldableG: Foldable<G>

  override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<K2<Compose.T, F, G>, A>): B {
    return foldableF.foldl(initial, { acc: B, ga: K1<G, A> -> foldableG.foldl(acc, f, ga) }, Compose.narrow(v).value)
  }

  override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<K2<Compose.T, F, G>, A>): B {
    return foldableF.foldr(initial, { ga: K1<G, A>, acc: B -> foldableG.foldr(acc, f, ga) }, Compose.narrow(v).value)
  }

  override fun <A> firstOrNone(v: K1<K2<Compose.T, F, G>, A>): Maybe<A> =
    foldableF.firstMap(Compose.narrow(v).value) { foldableG.firstOrNone(it) }

  override fun <A, B> firstMap(v: K1<K2<Compose.T, F, G>, A>, f: (A) -> Maybe<B>): Maybe<B> =
    foldableF.firstMap(Compose.narrow(v).value) { foldableG.firstMap(it, f) }

  override fun <A> length(v: K1<K2<Compose.T, F, G>, A>): Int =
    foldableF.foldl(0, { acc, ga -> Math.addExact(acc, foldableG.length(ga)) }, Compose.narrow(v).value)

  override fun <A> isEmpty(v: K1<K2<Compose.T, F, G>, A>): Boolean =
    foldableF.firstMap(Compose.narrow(v).value) {
      if (foldableG.isEmpty(it)) Maybe.None() else Maybe.Just(Unit)
    } is Maybe.None
}
