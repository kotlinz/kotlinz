package com.github.kotlinz.kotlinz.data.freeselective

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.ConstSelective
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Selective
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/**
 * The (rigid) free selective functor over an arbitrary type constructor `F`.
 *
 * A program combines instructions with maps and conditional branches. Every possible instruction is known up front, so programs can be analysed
 * statically ([effects], [necessaryEffects], [analyze]) and later interpreted into any [Selective]
 * with [foldMap]. It sits between [com.github.kotlinz.kotlinz.data.freeap.FreeAp] (no branching)
 * and [com.github.kotlinz.kotlinz.data.free.Free] (arbitrary, opaque branching).
 *
 * Instances: [FreeSelectiveFunctor], [FreeSelectiveSelective].
 *
 * ```kotlin
 * val s = FreeSelective.selective<Read.T>()
 * val program = s.ifS(read("verbose") { it == "yes" }, read("log") { it }, FreeSelective.pure("quiet"))
 * program.effects()          // [verbose, log]: every instruction that may run
 * program.necessaryEffects() // [verbose]: the instructions that always run
 * program.foldMap(config, object: MaybeSelective {})
 * ```
 */
sealed class FreeSelective<F, A>: K2<FreeSelective.T, F, A> {
  class T

  companion object {
    /** Downcasts a higher-kinded representation back to [FreeSelective]. */
    fun <F, A> narrow(v: K1<K1<T, F>, A>): FreeSelective<F, A> = v as FreeSelective<F, A>
    /** Wraps a value into a program with no effects. */
    fun <F, A> pure(v: A): FreeSelective<F, A> = Pure(v)
    /** Lifts a single instruction into a program that always runs it. */
    fun <F, A> lift(fa: K1<F, A>): FreeSelective<F, A> = Select(Pure(Either.Left(Unit)), fa) { a, _ -> a }
    /** Returns the [Selective] instance for [FreeSelective]. */
    fun <F> selective(): FreeSelectiveSelective<F> = object: FreeSelectiveSelective<F> {}
  }

  /** A program with no effects returning [value]. */
  class Pure<F, A>(val value: A): FreeSelective<F, A>()

  /** Runs [condition]; on `Left(x)` runs [effect] and combines its result `y` into `combine(y, x)`, on `Right(a)` skips it. */
  class Select<F, X, Y, A>(val condition: FreeSelective<F, Either<X, A>>, val effect: K1<F, Y>, val combine: (Y, X) -> A): FreeSelective<F, A>()

  private class Map<F, X, A>(val source: FreeSelective<F, X>, val transform: (X) -> A): FreeSelective<F, A>()
  private class Branch<F, X, A>(val condition: FreeSelective<F, Either<X, A>>, val handler: FreeSelective<F, (X) -> A>): FreeSelective<F, A>()

  /** Maps the result of this program without adding effects. */
  infix fun <B> fmap(f: (A) -> B): FreeSelective<F, B> = when (this) {
    is Pure -> Pure(f(value))
    else -> Map(this, f)
  }

  /**
   * Translates every instruction using [nt] during the fold. Each translation happens before the
   * corresponding `select` call, and [selective] determines how to combine or skip the translated effects.
   */
  fun <G> foldMap(nt: NaturalTransformation<F, G>, selective: Selective<G>): K1<G, A> =
    interpret(selective) { condition, effect, combine ->
      selective.select(condition, selective.fmap({ y -> { x: Any? -> combine(y, x) } }, nt(effect)))
    }

  /** Translates the instruction set from `F` to `G` without interpreting. */
  fun <G> hoist(nt: NaturalTransformation<F, G>): FreeSelective<G, A> =
    narrow(interpret(selective<G>()) { condition, effect, combine ->
      Select(narrow(condition), nt(effect), combine)
    })

  /** Every instruction that may run, in program order (an over-approximation). */
  fun effects(): List<K1<F, *>> = collectEffects(necessaryOnly = false)

  /** The instructions that run in every execution (an under-approximation). */
  fun necessaryEffects(): List<K1<F, *>> = collectEffects(necessaryOnly = true)

  internal fun <X, B> selectWith(
    condition: FreeSelective<F, Either<X, B>>,
    handler: (A) -> (X) -> B
  ): FreeSelective<F, B> = when (this) {
    is Pure -> condition.fmap { either ->
      when (either) {
        is Either.Left -> handler(value)(either.value)
        is Either.Right -> either.value
      }
    }
    else -> Branch(condition, fmap(handler))
  }

  /** Interprets the program back into `F` itself when `F` is already a [Selective]. */
  fun retract(selective: Selective<F>): K1<F, A> = foldMap(NaturalTransformation.identity(), selective)

  /** Statically folds every possible instruction into the monoid [type] via [nt], without running the program. */
  fun <M: Monoid<*, M>> analyze(type: Class<M>, nt: NaturalTransformation<F, K1<Const.T, M>>): M {
    val monoid = type.getConstructor().newInstance()
    val selective = ConstSelective.from(MonoidOf(monoid.mzero(), monoid::op))
    return Const.narrow(foldMap(nt, selective)).value
  }

  @Suppress("UNCHECKED_CAST")
  private fun <G> interpret(
    selective: Selective<G>,
    instruction: (K1<G, Either<Any?, Any?>>, K1<F, Any?>, (Any?, Any?) -> Any?) -> K1<G, Any?>
  ): K1<G, A> {
    val results = ArrayDeque<K1<G, Any?>>()
    visitPostOrder(necessaryOnly = false) { node ->
      val result: K1<G, Any?> = when (node) {
        is Pure -> selective.pure(node.value)
        is Map<F, *, *> -> selective.fmap((node as Map<F, Any?, Any?>).transform, results.removeLast())
        is Select<F, *, *, *> -> {
          val step = node as Select<F, Any?, Any?, Any?>
          instruction(results.removeLast() as K1<G, Either<Any?, Any?>>, step.effect, step.combine)
        }
        is Branch<F, *, *> -> {
          val handler = results.removeLast() as K1<G, (Any?) -> Any?>
          selective.select(results.removeLast() as K1<G, Either<Any?, Any?>>, handler)
        }
      }
      results.addLast(result)
    }
    return results.single() as K1<G, A>
  }

  private fun collectEffects(necessaryOnly: Boolean): List<K1<F, *>> = buildList {
    visitPostOrder(necessaryOnly) { node ->
      if (node is Select<F, *, *, *> && (!necessaryOnly || node.condition.isPureLeft())) add(node.effect)
    }
  }

  private fun visitPostOrder(necessaryOnly: Boolean, visit: (FreeSelective<F, *>) -> Unit) {
    val pending = ArrayDeque<Pair<FreeSelective<F, *>, Boolean>>()
    pending.addLast(this to false)
    while (pending.isNotEmpty()) {
      val (node, ready) = pending.removeLast()
      if (ready) {
        visit(node)
      } else {
        pending.addLast(node to true)
        when (node) {
          is Pure -> Unit
          is Map<F, *, *> -> pending.addLast(node.source to false)
          is Select<F, *, *, *> -> pending.addLast(node.condition to false)
          is Branch<F, *, *> -> {
            if (!necessaryOnly || node.condition.isPureLeft()) pending.addLast(node.handler to false)
            pending.addLast(node.condition to false)
          }
        }
      }
    }
  }

  private fun FreeSelective<F, *>.isPureLeft(): Boolean = this is Pure && value is Either.Left<*, *>
}
