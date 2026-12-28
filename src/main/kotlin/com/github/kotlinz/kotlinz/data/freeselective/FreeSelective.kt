package com.github.kotlinz.kotlinz.data.freeselective

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.collectConcatenation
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
  class Select<F, X, Y, A> internal constructor(internal val node: Node<F, A>): FreeSelective<F, A>() {
    constructor(condition: FreeSelective<F, Either<X, A>>, effect: K1<F, Y>, combine: (Y, X) -> A):
      this(Instruction(condition, effect, combine))

    @Suppress("UNCHECKED_CAST")
    private val instruction: Instruction<F, X, Y, A> by lazy { (this as FreeSelective<F, A>).project(node) as Instruction<F, X, Y, A> }

    val condition: FreeSelective<F, Either<X, A>> get() = instruction.condition
    val effect: K1<F, Y> get() = instruction.effect
    val combine: (Y, X) -> A get() = instruction.combine
  }

  internal sealed interface Node<F, A>
  private class Instruction<F, X, Y, A>(
    val condition: FreeSelective<F, Either<X, A>>, val effect: K1<F, Y>, val combine: (Y, X) -> A
  ): Node<F, A>
  private class Map<F, X, A>(val source: FreeSelective<F, X>, val transform: (X) -> A): Node<F, A>
  private class Branch<F, X, A>(val condition: FreeSelective<F, Either<X, A>>, val handler: FreeSelective<F, (X) -> A>): Node<F, A>

  /** Maps the result of this program without adding effects. */
  infix fun <B> fmap(f: (A) -> B): FreeSelective<F, B> = when (this) {
    is Pure -> Pure(f(value))
    is Select<*, *, *, *> -> Select<F, Any?, Any?, B>(Map(this, f))
  }

  /**
   * Translates every instruction using [nt] during the fold. Each translation happens before the
   * corresponding `select` call, and [selective] determines how to combine or skip the translated effects.
   */
  @Suppress("UNCHECKED_CAST")
  fun <G> foldMap(nt: NaturalTransformation<F, G>, selective: Selective<G>): K1<G, A> {
    var result = selective.pure(Evaluation())
    visitPostOrder(necessaryOnly = false, beforeHandler = {
      result = selective.fmap(Evaluation::enterHandler, result)
    }) { node ->
      result = when (node) {
        is Pure -> selective.fmap({ it.push(node.value) }, result)
        is Select<F, *, *, *> -> when (val step = node.node) {
          is Instruction<F, *, *, *> -> {
            step as Instruction<F, Any?, Any?, Any?>
            selective.select(
              selective.fmap(Evaluation::instructionCondition, result),
              selective.fmap({ y -> { state: Evaluation -> state.combine(y, step.combine) } }, nt(step.effect))
            )
          }
          is Map<F, *, *> -> selective.fmap({ it.map((step as Map<F, Any?, Any?>).transform) }, result)
          is Branch<F, *, *> -> selective.fmap(Evaluation::exitHandler, result)
        }
      }
    }
    return selective.fmap({ it.values!!.value as A }, result)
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
    is Select<*, *, *, *> -> Select<F, Any?, Any?, B>(Branch(condition, fmap(handler)))
  }

  /** Interprets the program back into `F` itself when `F` is already a [Selective]. */
  fun retract(selective: Selective<F>): K1<F, A> = foldMap(NaturalTransformation.identity(), selective)

  /** Statically folds every possible instruction into the monoid [type] via [nt], without running the program. */
  fun <M: Monoid<*, M>> analyze(type: Class<M>, nt: NaturalTransformation<F, K1<Const.T, M>>): M {
    collectConcatenation(type, nt, ::foldMap)?.let { return it }
    val selective = ConstSelective.from(MonoidOf.forReduction(type))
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
        is Select<F, *, *, *> -> when (val step = node.node) {
          is Instruction<F, *, *, *> -> {
            step as Instruction<F, Any?, Any?, Any?>
            instruction(results.removeLast() as K1<G, Either<Any?, Any?>>, step.effect, step.combine)
          }
          is Map<F, *, *> -> selective.fmap((step as Map<F, Any?, Any?>).transform, results.removeLast())
          is Branch<F, *, *> -> {
            val handler = results.removeLast() as K1<G, (Any?) -> Any?>
            selective.select(results.removeLast() as K1<G, Either<Any?, Any?>>, handler)
          }
        }
      }
      results.addLast(result)
    }
    return results.single() as K1<G, A>
  }

  private fun collectEffects(necessaryOnly: Boolean): List<K1<F, *>> = buildList {
    visitPostOrder(necessaryOnly) { node ->
      val step = (node as? Select<F, *, *, *>)?.node
      if (step is Instruction<F, *, *, *> && (!necessaryOnly || step.condition.isPureLeft())) add(step.effect)
    }
  }

  private fun visitPostOrder(
    necessaryOnly: Boolean,
    beforeHandler: () -> Unit = {},
    visit: (FreeSelective<F, *>) -> Unit
  ) {
    val pending = ArrayDeque<Pair<FreeSelective<F, *>, Boolean>?>()
    pending.addLast(this to false)
    while (pending.isNotEmpty()) {
      val entry = pending.removeLast()
      if (entry == null) {
        beforeHandler()
        continue
      }
      val (node, ready) = entry
      if (ready) {
        visit(node)
      } else {
        pending.addLast(node to true)
        when (node) {
          is Pure -> Unit
          is Select<F, *, *, *> -> when (val step = node.node) {
            is Instruction<F, *, *, *> -> pending.addLast(step.condition to false)
            is Map<F, *, *> -> pending.addLast(step.source to false)
            is Branch<F, *, *> -> {
              if (!necessaryOnly || step.condition.isPureLeft()) {
                pending.addLast(step.handler to false)
                pending.addLast(null)
              }
              pending.addLast(step.condition to false)
            }
          }
        }
      }
    }
  }

  private fun FreeSelective<F, *>.isPureLeft(): Boolean = this is Pure && value is Either.Left<*, *>

  // Project one instruction for the public Select properties, leaving its condition deferred.
  @Suppress("UNCHECKED_CAST")
  private fun project(node: Node<F, A>): Instruction<F, Any?, Any?, Any?> {
    val projectInstruction = DeepRecursiveFunction<Node<F, *>, Instruction<F, Any?, Any?, Any?>> { step ->
      when (step) {
        is Instruction<F, *, *, *> -> step as Instruction<F, Any?, Any?, Any?>
        is Map<F, *, *> -> {
          val mapped = step as Map<F, Any?, Any?>
          val source = callRecursive((mapped.source as Select<F, *, *, *>).node)
          Instruction(source.condition.fmap { result ->
            when (result) {
              is Either.Left -> result
              is Either.Right -> Either.Right(mapped.transform(result.value))
            }
          }, source.effect, ProjectedCombine.Mapped(source.combine, mapped.transform))
        }
        is Branch<F, *, *> -> {
          val branch = step as Branch<F, Any?, Any?>
          val handler = callRecursive((branch.handler as Select<F, *, *, *>).node)
          branch.project(handler as Instruction<F, Any?, Any?, (Any?) -> Any?>) as Instruction<F, Any?, Any?, Any?>
        }
      }
    }
    return projectInstruction(node)
  }

  private fun Branch<F, Any?, Any?>.project(
    handler: Instruction<F, Any?, Any?, (Any?) -> Any?>
  ): Instruction<F, Pair<Any?, Any?>, Any?, Any?> {
    val pending = handler.condition.fmap<(Any?) -> Either<Pair<Any?, Any?>, Any?>> { result ->
      { x: Any? ->
        when (result) {
          is Either.Left -> Either.Left(Pair(result.value, x))
          is Either.Right -> Either.Right(result.value(x))
        }
      }
    }
    val nested = condition.fmap<Either<Any?, Either<Pair<Any?, Any?>, Any?>>> { result ->
      when (result) {
        is Either.Left -> Either.Left(result.value)
        is Either.Right -> Either.Right(Either.Right(result.value))
      }
    }
    return Instruction(pending.selectWith(nested) { it }, handler.effect, ProjectedCombine.Branched(handler.combine))
  }
}

private sealed class ProjectedCombine(
  private val inner: (Any?, Any?) -> Any?
): (Any?, Any?) -> Any? {
  class Mapped(inner: (Any?, Any?) -> Any?, val transform: (Any?) -> Any?): ProjectedCombine(inner)
  class Branched(inner: (Any?, Any?) -> Any?): ProjectedCombine(inner)

  override fun invoke(y: Any?, x: Any?): Any? {
    val continuations = ArrayDeque<(Any?) -> Any?>()
    var combine: (Any?, Any?) -> Any? = this
    var input = x
    while (combine is ProjectedCombine) {
      when (combine) {
        is Mapped -> continuations.addLast(combine.transform)
        is Branched -> {
          val (handlerInput, argument) = input as Pair<*, *>
          continuations.addLast { result ->
            @Suppress("UNCHECKED_CAST")
            (result as (Any?) -> Any?)(argument)
          }
          input = handlerInput
        }
      }
      combine = combine.inner
    }
    return continuations.asReversed().fold(combine(y, input)) { result, apply -> apply(result) }
  }
}

// Immutable because a target may defer or replay evaluation of the same prefix.
private class Value(val value: Any?, val previous: Value?)

private class Evaluation(val values: Value? = null, private val skipped: Int = 0) {
  fun push(value: Any?): Evaluation = if (skipped == 0) Evaluation(Value(value, values)) else this

  fun map(transform: (Any?) -> Any?): Evaluation =
    if (skipped == 0) replace(transform(values!!.value)) else this

  fun enterHandler(): Evaluation = when {
    skipped > 0 -> Evaluation(values, skipped + 1)
    values!!.value is Either.Right<*, *> -> Evaluation(values, 1)
    else -> this
  }

  @Suppress("UNCHECKED_CAST")
  fun exitHandler(): Evaluation = when {
    skipped > 1 -> Evaluation(values, skipped - 1)
    skipped == 1 -> replace((values!!.value as Either.Right<*, *>).value)
    else -> {
      val handler = values!!.value as (Any?) -> Any?
      val condition = values.previous!!
      Evaluation(Value(handler((condition.value as Either.Left<*, *>).value), condition.previous))
    }
  }

  fun instructionCondition(): Either<Evaluation, Evaluation> = when {
    skipped > 0 -> Either.Right(this)
    else -> when (val condition = values!!.value as Either<*, *>) {
      is Either.Left -> Either.Left(this)
      is Either.Right -> Either.Right(replace(condition.value))
    }
  }

  fun combine(effect: Any?, combine: (Any?, Any?) -> Any?): Evaluation =
    replace(combine(effect, (values!!.value as Either.Left<*, *>).value))

  private fun replace(value: Any?): Evaluation = Evaluation(Value(value, values!!.previous))
}
