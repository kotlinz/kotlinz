package com.github.kotlinz.kotlinz.data.fix

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.Functor

/**
 * The greatest fixed point of a functor `F`. A value either holds an embedded layer or a seed and a [Coalgebra]
 * that expands it one layer at a time.
 *
 * Layers are produced on demand by [project], so `Nu` can describe infinite structures such as
 * streams. If `fmap` eagerly visits every child, [cata], [toFix] and [toMu] cannot return on
 * infinite structures. If `fmap` defers recursion, these operations can return after a finite prefix.
 *
 * ```kotlin
 * val naturals = Nu.unfold({ n: Int -> StreamF(n, n + 1) }, 0)
 * naturals.project(streamFunctor) // StreamF(0, <Nu seeded with 1>)
 * ```
 */
class Nu<F> private constructor(private val expand: (Functor<F>) -> K1<F, Nu<F>>) {
  companion object {
    /** Builds a value from a [seed] and the [coalgebra] that expands it (anamorphism). */
    fun <F, A> unfold(coalgebra: Coalgebra<F, A>, seed: A): Nu<F> = Nu { functor ->
      functor.fmap({ next -> unfold(coalgebra, next) }, coalgebra(seed))
    }

    /** Wraps a [Fix] value, expanding it layer by layer. */
    fun <F> fromFix(fix: Fix<F>): Nu<F> = unfold({ f: Fix<F> -> f.unfix }, fix)

    /** Builds a value from one layer whose children are already [Nu] values. */
    @Suppress("UNUSED_PARAMETER")
    fun <F> embed(functor: Functor<F>, layer: K1<F, Nu<F>>): Nu<F> = Nu { layer }
  }

  /** Expands the outermost layer, whose children are again lazily unfolded values. */
  fun project(functor: Functor<F>): K1<F, Nu<F>> = expand(functor)

  /**
   * Folds this value with [algebra] without building an intermediate structure.
   * When `fmap` defers recursion, the fold can return on an infinite value if [algebra] forces only
   * finitely many recursive results.
   */
  fun <A> cata(functor: Functor<F>, algebra: Algebra<F, A>): A =
    algebra(functor.fmap({ child -> child.cata(functor, algebra) }, project(functor)))

  /** Builds a [Fix] whose children remain deferred if `fmap` is lazy. */
  fun toFix(functor: Functor<F>): Fix<F> = cata(functor) { layer: K1<F, Fix<F>> -> Fix(layer) }

  /** Wraps the result of [toFix] in a [Mu] without forcing deferred children. */
  fun toMu(functor: Functor<F>): Mu<F> = Mu.fromFix(functor, toFix(functor))
}
