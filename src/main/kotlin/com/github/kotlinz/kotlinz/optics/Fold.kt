package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.monoidof.reduceMapped
import com.github.kotlinz.kotlinz.type.Foldable

/**
 * A read-only view of zero or more `A`s inside an `S`.
 *
 * Profunctor encoding: a `Fold` lifts a [Forget] (whose output type is phantom) through the
 * structure, combining the results with a monoid, via [runFold]. Every [Traversal] and [Getter] is
 * a `Fold`. Use the [Fold] factories and the [foldMapOf] / [toListOf] / [preview] helpers.
 *
 * ```kotlin
 * val digits = Fold { s: String -> s.filter(Char::isDigit).toList() }
 * digits.toListOf("a1b2")                                        // [1, 2]
 * digits.preview("abc")                                          // None
 * digits.foldMapOf(MonoidOf(0) { a, b -> a + b }, { it.digitToInt() }, "a1b2") // 3
 * ```
 */
interface Fold<S, A> {
  /** Runs [pab] on every focus, combining the results with [monoid]. */
  fun <R> runFold(monoid: MonoidOf<R>, pab: Forget<R, A, A>): Forget<R, S, S>

  /** Hosts fold constructors such as [fromFoldable]. */
  companion object
}

/** Builds a [Fold] from a function listing the foci. */
fun <S, A> Fold(toList: (S) -> List<A>): Fold<S, A> = object : PreviewableFold<S, A> {
  override fun <B> firstMappedFocus(s: S, f: (A) -> Maybe<B>): Maybe<B> =
    toList(s).asSequence().map(f).firstOrNull { it is Maybe.Just } ?: Maybe.None()

  override fun <R> runFold(monoid: MonoidOf<R>, pab: Forget<R, A, A>): Forget<R, S, S> =
    Forget { s ->
      val foci = toList(s)
      monoid.reduceMapped { emit -> foci.forEach { emit(pab.run(it)) } }
    }
}

/** The fold over every element of a [foldable] container. */
fun <F, A> Fold.Companion.fromFoldable(foldable: Foldable<F>): Fold<K1<F, A>, A> = object : PreviewableFold<K1<F, A>, A> {
  override fun firstFocus(s: K1<F, A>): Maybe<A> = foldable.firstOrNone(s)

  override fun <B> firstMappedFocus(s: K1<F, A>, f: (A) -> Maybe<B>): Maybe<B> = foldable.firstMap(s, f)

  override fun <R> runFold(monoid: MonoidOf<R>, pab: Forget<R, A, A>): Forget<R, K1<F, A>, K1<F, A>> =
    Forget { fa -> foldable.foldMap(monoid, pab.run, fa) }
}

/** Maps every focus with [f] and combines the results with [monoid]. */
fun <S, A, R> Fold<S, A>.foldMapOf(monoid: MonoidOf<R>, f: (A) -> R, s: S): R = runFold(monoid, Forget(f)).run(s)

/** Collects every focus in order. */
fun <S, A> Fold<S, A>.toListOf(s: S): List<A> = foldMapOf(Chain.monoid<A>(), { Chain.one(it) }, s).toList()

/** Returns the first focus, if any. */
fun <S, A> Fold<S, A>.preview(s: S): Maybe<A> =
  if (this is PreviewableFold<S, A>) firstFocus(s) else foldMapOf(firstJust(), { Maybe.Just(it) }, s)

/** Composes with [other], folding first through this fold and then through [other]. */
infix fun <S, A, C> Fold<S, A>.andThen(other: Fold<A, C>): Fold<S, C> = object : ComposedPreview<S, A, C>(this, other) {
  override fun <R> runFold(monoid: MonoidOf<R>, pab: Forget<R, C, C>): Forget<R, S, S> =
    this@andThen.runFold(monoid, other.runFold(monoid, pab))
}

internal interface PreviewableFold<S, A> : Fold<S, A> {
  fun firstFocus(s: S): Maybe<A> = firstMappedFocus(s) { Maybe.Just(it) }
  fun <B> firstMappedFocus(s: S, f: (A) -> Maybe<B>): Maybe<B>
}

internal abstract class ComposedPreview<S, A, C>(
  private val outer: Fold<S, A>,
  private val inner: Fold<A, C>
) : PreviewableFold<S, C> {
  override fun firstFocus(s: S): Maybe<C> = outer.previewWith(s) { inner.preview(it) }

  override fun <B> firstMappedFocus(s: S, f: (C) -> Maybe<B>): Maybe<B> =
    outer.previewWith(s) { inner.previewWith(it, f) }
}

private fun <S, A, B> Fold<S, A>.previewWith(s: S, f: (A) -> Maybe<B>): Maybe<B> =
  if (this is PreviewableFold<S, A>) firstMappedFocus(s, f) else foldMapOf(firstJust(), f, s)
