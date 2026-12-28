package com.github.kotlinz.kotlinz.data.freeap

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.collectConcatenation
import com.github.kotlinz.kotlinz.data.const.ConstApplicative
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

/**
 * The free applicative over an arbitrary type constructor `F`.
 *
 * Effects form a static list, so programs can be inspected without running them
 * (e.g. collecting required config keys with [analyze]) and later interpreted into any
 * [Applicative] with [foldMap]. Prefer it over [com.github.kotlinz.kotlinz.data.free.Free]
 * when later instructions never depend on earlier results.
 *
 * Instances: [FreeApFunctor], [FreeApApplicative].
 *
 * ```kotlin
 * fun <A> read(key: String, parse: (String) -> A): FreeAp<Read.T, A> = FreeAp.lift(Read(key, parse))
 *
 * val user = read("name") { it } ap (read("age") { it.toInt() } fmap { age -> { name: String -> "$name:$age" } })
 * user.analyze(SumMonoid::class.java, count).value // 2 instructions, nothing executed
 * Identity.narrow(user.foldMap(config, object: IdentityMonad {})).value
 * ```
 */
sealed class FreeAp<F, A>: K2<FreeAp.T, F, A> {
  class T

  companion object {
    /** Downcasts a higher-kinded representation back to [FreeAp]. */
    fun <F, A> narrow(v: K1<K1<T, F>, A>): FreeAp<F, A> = v as FreeAp<F, A>
    /** Wraps a value into a program with no effects. */
    fun <F, A> pure(v: A): FreeAp<F, A> = Pure(v)
    /** Lifts a single instruction into a [FreeAp] program. */
    fun <F, A> lift(fa: K1<F, A>): FreeAp<F, A> = Lift(fa)
    /** Returns the [Applicative] instance for [FreeAp]. */
    fun <F> applicative(): FreeApApplicative<F> = object: FreeApApplicative<F> {}
  }

  /** A program with no effects returning [value]. */
  class Pure<F, A>(val value: A): FreeAp<F, A>()

  /** Runs the instruction [fx], then applies the function produced by [next] to its result. */
  class Ap<F, X, A>(val fx: K1<F, X>, val next: FreeAp<F, (X) -> A>): FreeAp<F, A>()

  /** Maps the result of this program without adding effects. */
  infix fun <B> fmap(f: (A) -> B): FreeAp<F, B> =
    when (this) {
      is Pure -> Pure(f(value))
      else -> Mapped(this, f)
    }

  /** Interprets every instruction into [applicative] using [nt]. */
  @Suppress("UNCHECKED_CAST")
  fun <G> foldMap(nt: NaturalTransformation<F, G>, applicative: Applicative<G>): K1<G, A> {
    // Each node pairs its children with the types expected by its own operation.
    val fold = DeepRecursiveFunction<FreeAp<F, *>, K1<G, *>> { program ->
      when (program) {
        is Pure -> applicative.pure(program.value)
        is Lift -> nt(program.instruction)
        is Mapped<*, *, *> -> {
          val mapped = program as Mapped<F, Any?, *>
          applicative.fmap(mapped.transform, callRecursive(mapped.source) as K1<G, Any?>)
        }
        is Applied<*, *, *> -> {
          val applied = program as Applied<F, Any?, *>
          val function = callRecursive(applied.function) as K1<G, (Any?) -> Any?>
          val argument = callRecursive(applied.argument) as K1<G, Any?>
          applicative.ap(function, argument)
        }
        is Ap<*, *, *> -> {
          val ap = program as Ap<F, Any?, *>
          val function = applicative.fmap({ x: Any? -> { g: (Any?) -> Any? -> g(x) } }, nt(ap.fx))
          val next = callRecursive(ap.next) as K1<G, (Any?) -> Any?>
          applicative.ap(function, next)
        }
      }
    }
    return fold(this) as K1<G, A>
  }

  /** Translates the instruction set from `F` to `G` without interpreting. */
  fun <G> hoist(nt: NaturalTransformation<F, G>): FreeAp<G, A> {
    val lift = object: NaturalTransformation<F, K1<T, G>> {
      override fun <B> invoke(fa: K1<F, B>): FreeAp<G, B> = FreeAp.lift(nt(fa))
    }
    return narrow(foldMap(lift, applicative<G>()))
  }

  /** Applies the function produced by [f] to the result of this program; effects of [f] come first. */
  infix fun <B> ap(f: FreeAp<F, (A) -> B>): FreeAp<F, B> =
    when (f) {
      is Pure -> fmap(f.value)
      else -> Applied(f, this)
    }

  /** Interprets the program back into `F` itself when `F` is already an [Applicative]. */
  fun retract(applicative: Applicative<F>): K1<F, A> = foldMap(NaturalTransformation.identity(), applicative)

  /** Statically folds every instruction into the monoid [type] via [nt], without running the program. */
  fun <M: Monoid<*, M>> analyze(type: Class<M>, nt: NaturalTransformation<F, K1<Const.T, M>>): M {
    collectConcatenation(type, nt, ::foldMap)?.let { return it }
    val applicative = ConstApplicative.from(MonoidOf.forReduction(type))
    return Const.narrow(foldMap(nt, applicative)).value
  }

  private class Lift<F, A>(val instruction: K1<F, A>): FreeAp<F, A>()
  private class Mapped<F, X, A>(val source: FreeAp<F, X>, val transform: (X) -> A): FreeAp<F, A>()
  private class Applied<F, X, A>(val function: FreeAp<F, (X) -> A>, val argument: FreeAp<F, X>): FreeAp<F, A>()
}
