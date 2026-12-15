package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.syntax.MonadScope

/**
 * A backtracking parser: a function from the input and a start offset to a [ParseResult].
 *
 * Failures carry the absolute offset where they happened and what was expected there ([ParseError]).
 * [orElse] backtracks fully, retrying the alternative from the same offset even after the first
 * branch consumed input, and reports the furthest error, including expectations from attempts that
 * ended a repetition (see [ParseResult.Success.hint]); [label] renames or hides expectations.
 * Recursive grammars are tied with [defer].
 * A parser yields at most one result per run, so `fx` (single-shot) is sufficient.
 *
 * Instances: [ParserFunctor], [ParserApplicative], [ParserMonad], [ParserAlternative], [ParserMonadPlus].
 *
 * ```kotlin
 * val digit = Parser.satisfy("digit") { it.isDigit() }
 * val number = Parser.some(digit) bind { digits ->
 *   digits.joinToString("").toIntOrNull()?.let { Parser.pure(it) } ?: Parser.fail("integer in 0..${Int.MAX_VALUE}")
 * }
 * val list = Parser.char('[') keepRight Parser.sepBy(number, Parser.char(',')) keepLeft Parser.char(']')
 * list.parseAll("[1,22,3]") // Success([1, 22, 3], 8)
 * ```
 *
 * @property run parses `input` starting at the given offset.
 */
class Parser<A> private constructor(
  private val operation: ParserOperation<A>,
): K1<Parser.T, A> {
  constructor(run: (String, Int) -> ParseResult<A>): this(ParserPrimitive { input, position, _ -> run(input, position) })

  @Suppress("UNCHECKED_CAST")
  val run: (String, Int) -> ParseResult<A> = { input, position ->
    ParseWork.withDefaultLimit { work ->
      work.charge(position) ?: when (operation) {
        is ParserPrimitive -> operation.evaluate(input, position, work)
        is ParserCombinator -> runCombinators(operation, input, position, work) as ParseResult<A>
      }.materializeDiagnostics()
    }
  }

  class T

  companion object {
    /** Default work budget in one parse. See [parse] for the units charged. */
    const val defaultWorkLimit = 1_000_000

    /** Downcasts a higher-kinded representation back to [Parser]. */
    fun <A> narrow(v: K1<T, A>): Parser<A> = v as Parser<A>

    @Suppress("UNCHECKED_CAST")
    internal fun <A, B> bound(source: K1<T, A>, next: (A) -> K1<T, B>): Parser<B> =
      Parser(ParserBind(source) { value -> narrow(next(value as A)) })

    internal fun <A> withWork(evaluate: (String, Int, ParseWork) -> ParseResult<A>): Parser<A> =
      Parser(ParserPrimitive(evaluate))

    internal fun <A> alternative(left: Parser<A>, right: Parser<A>): Parser<A> =
      Parser(ParserOrElse(left, right))

    @Suppress("UNCHECKED_CAST")
    internal fun <A, B> mapped(source: K1<T, A>, transform: (A) -> B): Parser<B> =
      Parser(ParserMap(source) { transform(it as A) })

    @Suppress("UNCHECKED_CAST")
    internal fun <A, B> applied(source: K1<T, A>, argument: (A) -> Parser<B>): Parser<B> =
      Parser(ParserApply(source) { argument(it as A) })

    // Run built-in combinator loops on the same trampoline.
    private fun runCombinators(
      root: ParserCombinator<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> =
      DeepRecursiveFunction<ParserInvocation, ParseResult<Any?>> { (operation, offset) ->
        when (operation) {
          is ParserBind<*> -> runBind(operation, input, offset, work)
          is ParserMap<*> -> when (val result = runNode(narrow(operation.source), input, offset, work)) {
            is ParseResult.Success -> ParseResult.Success(operation.transform(result.value), result.position, result.hint)
            is ParseResult.Failure, is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
          }
          is ParserApply<*> -> when (val result = runNode(narrow(operation.source), input, offset, work)) {
            is ParseResult.Success -> {
              val next = runNode(operation.argument(result.value), input, result.position, work)
              val diagnostics = ParseDiagnostics()
              diagnostics.record(result.hint)
              diagnostics.finishSequence(next)
            }
            is ParseResult.Failure, is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
          }
          is ParserLabel<*> -> runLabel(operation, input, offset, work)
          is ParserLookahead<*> -> runLookahead(operation, input, offset, work)
          is ParserMany<*> -> runMany(operation.child, input, offset, work)
          is ParserChoice<*> -> runChoice(operation.alternatives, input, offset, work)
          is ParserOrElse<*> -> runOrElse(operation, input, offset, work)
        }
      }(ParserInvocation(root, position))

    private suspend fun EvaluationScope.runNode(
      parser: Parser<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      work.charge(position)?.let { return it }
      return when (val operation = parser.operation) {
        is ParserPrimitive -> operation.evaluate(input, position, work)
        is ParserCombinator -> callRecursive(ParserInvocation(operation, position))
      }
    }

    private suspend fun EvaluationScope.runMany(
      child: Parser<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<List<Any?>> {
      val values = mutableListOf<Any?>()
      val diagnostics = RepetitionDiagnostics()
      var offset = position
      while (true) {
        when (val result = runNode(child, input, offset, work)) {
          is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> return result
          is ParseResult.Failure -> {
            diagnostics.add(result.error)
            break
          }
          is ParseResult.Success -> {
            diagnostics.add(result.hint)
            if (result.position <= offset) break
            values.add(result.value)
            offset = result.position
          }
        }
      }
      return success(values, offset, diagnostics.hint())
    }

    private suspend fun EvaluationScope.runLookahead(
      lookahead: ParserLookahead<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      val expected = lookahead.expected
      return when (val result = runNode(lookahead.source, input, position, work)) {
        is ParseResult.Success -> if (expected == null) ParseResult.Success(result.value, position)
          else failure(position, expected)
        is ParseResult.Failure -> if (expected == null) result else ParseResult.Success(Unit, position)
        is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
      }
    }

    private suspend fun EvaluationScope.runChoice(
      alternatives: Array<out Parser<*>>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      val diagnostics = ParseDiagnostics()
      diagnostics.record(ParseError(position, emptySet()))
      for (alternative in alternatives) {
        when (val result = runNode(alternative, input, position, work)) {
          is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> return result
          is ParseResult.Success -> {
            diagnostics.record(result.hint)
            return diagnostics.finish(result)
          }
          is ParseResult.Failure -> diagnostics.record(result.error)
        }
      }
      return diagnostics.finish(ParseResult.Failure(ParseError(position, emptySet())))
    }

    private suspend fun EvaluationScope.runOrElse(
      root: ParserOrElse<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      // The root is already charged by run. Charge nested wrappers before descending into them.
      val pending = ArrayDeque<Parser<*>>()
      pending.addLast(root.right)
      var branch: Parser<*> = root.left
      var diagnostics: ParseDiagnostics? = null
      while (true) {
        val alternative = branch.operation
        if (alternative is ParserOrElse<*>) {
          work.charge(position)?.let { return it }
          pending.addLast(alternative.right)
          branch = alternative.left
          continue
        }

        val result = runNode(branch, input, position, work)
        if (result !is ParseResult.Failure || pending.isEmpty()) {
          if (result is ParseResult.Success) diagnostics?.record(result.hint)
          return diagnostics?.finish(result) ?: result
        }
        val failures = diagnostics ?: ParseDiagnostics().also { diagnostics = it }
        failures.record(result.error)
        branch = pending.removeLast()
      }
    }

    private suspend fun EvaluationScope.runBind(
      root: ParserBind<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      val pending = ArrayDeque<BindFrame>()
      pending.addLast(root)
      var source = narrow(root.source)
      var offset = position

      var diagnostics = ParseDiagnostics()
      var continuing = false

      evaluate@ while (true) {
        val binding = source.operation
        if (binding is ParserBind<*>) {
          work.charge(offset)?.let { return it }
          if (continuing) {
            // A bind returned by a continuation has its own hint scope.
            pending.addLast(BindScope(diagnostics))
            diagnostics = ParseDiagnostics()
            continuing = false
          }
          pending.addLast(binding)
          source = narrow(binding.source)
          continue
        }

        var result = runNode(source, input, offset, work)
        if (result is ParseResult.WorkLimitExceeded || result is ParseResult.DepthLimitExceeded) return result
        while (pending.isNotEmpty()) {
          when (val frame = pending.removeLast()) {
            is ParserBind<*> -> if (result is ParseResult.Success) {
              diagnostics.record(result.hint)
              if (continuing) diagnostics.discardEclipsed(result.position)
              source = frame.next(result.value)
              offset = result.position
              continuing = true
              continue@evaluate
            }
            is BindScope -> {
              result = diagnostics.finishSequence(result)
              diagnostics = frame.diagnostics
              continuing = true
            }
          }
        }
        return diagnostics.finishSequence(result)
      }
    }

    private suspend fun EvaluationScope.runLabel(
      root: ParserLabel<*>,
      input: String,
      position: Int,
      work: ParseWork,
    ): ParseResult<Any?> {
      val names = mutableListOf(root.name)
      var source: Parser<*> = root.source
      while (true) {
        val labeling = source.operation as? ParserLabel<*> ?: break
        work.charge(position)?.let { return it }
        names.add(labeling.name)
        source = labeling.source
      }

      val result = runNode(source, input, position, work)
      if (result is ParseResult.WorkLimitExceeded || result is ParseResult.DepthLimitExceeded) return result
      return names.foldRight(result) { name, current -> relabel(current, position, name) }
    }

    // Monad
    /** Succeeds with [v] without consuming input. */
    fun <A> pure(v: A): Parser<A> = monad.pure(v)
    /** Flattens a parser that produces a parser. */
    fun <A> join(v: K1<T, K1<T, A>>): Parser<A> = monad.join(v)
    private val monad = object: ParserMonadPlus {}
    /**
     * Builds a [Parser] with monad comprehension syntax.
     * At most 96 `fx` evaluations may be active on the same thread. Further evaluations
     * return [ParseResult.DepthLimitExceeded] at their starting offset.
     */
    fun <A> fx(block: suspend MonadScope<T>.() -> A): Parser<A> = Parser { input, position ->
      ParserFx<A>(input, position).run(block)
    }

    // Alternative / MonadPlus
    /**
     * Fails without expectations when invoked. It is the identity of [orElse] when both sides
     * have enough work budget to finish.
     */
    fun <A> empty(): Parser<A> = monad.empty()
    /** Same as [empty]. */
    fun <A> mzero(): Parser<A> = monad.mzero()
    /** Tries each parser in order and returns the first success. */
    fun <A> choice(vararg parsers: Parser<A>): Parser<A> =
      Parser(ParserChoice(parsers.copyOf()))

    // Primitives
    /** Always fails, reporting [expected] at the current offset. */
    fun <A> fail(expected: String): Parser<A> = Parser { _, position -> failure(position, expected) }
    /** Consumes one character satisfying [predicate], reporting [expected] otherwise. */
    fun satisfy(expected: String, predicate: (Char) -> Boolean): Parser<Char> = satisfyParser(expected, predicate)
    /** Consumes any single character. */
    fun anyChar(): Parser<Char> = satisfy("any character") { true }
    /** Consumes the character [c]. */
    fun char(c: Char): Parser<Char> = satisfy("'$c'") { it == c }
    /** Consumes the exact string [s], failing at its start offset otherwise. */
    fun string(s: String): Parser<String> = stringParser(s)
    /** Succeeds only at the end of the input. */
    fun eof(): Parser<Unit> = eofParser()
    /**
     * Builds the parser lazily on first use; needed for recursive grammars.
     *
     * At most 64 deferred calls may be active within a parse run. Further calls return
     * [ParseResult.DepthLimitExceeded] at their starting offset.
     */
    fun <A> defer(f: () -> Parser<A>): Parser<A> = deferParser(f)

    // Repetition
    /** Applies [p] zero or more times; stops at the first failure or at a success that consumes nothing. */
    fun <A> many(p: Parser<A>): Parser<List<A>> = Parser(ParserMany(p))
    /** Applies [p] one or more times. */
    fun <A> some(p: Parser<A>): Parser<List<A>> = p bind { a -> many(p) fmap { listOf(a) + it } }
    /** Parses zero or more [p] separated by [sep]. */
    fun <A, S> sepBy(p: Parser<A>, sep: Parser<S>): Parser<List<A>> = sepBy1(p, sep) orElse pure(emptyList())
    /** Parses one or more [p] separated by [sep]. */
    fun <A, S> sepBy1(p: Parser<A>, sep: Parser<S>): Parser<List<A>> = p bind { a -> many(sep keepRight p) fmap { listOf(a) + it } }
  }

  // Monad
  /** Maps the parsed value. */
  infix fun <B> fmap(f: (A) -> B): Parser<B> = monad.fmap(f, this)
  /** Parses [f], then this, and applies the function to the value. */
  infix fun <B> ap(f: Parser<(A) -> B>): Parser<B> = monad.ap(f, this)
  /** Parses this, then the parser chosen by [f] from where this stopped. */
  infix fun <B> bind(f: (A) -> Parser<B>): Parser<B> = monad.bind(f, this)

  // Alternative
  /**
   * Tries this parser, falling back to [other] from the same offset on failure.
   * Propagates work and depth limit outcomes immediately. The wrapper itself uses one unit
   * of the work budget, so adding [empty] as a branch or regrouping alternatives can
   * change when the budget is exhausted. See [ParserAlternative] for the conditions on the laws.
   */
  infix fun orElse(other: Parser<A>): Parser<A> = monad.orElse(this, other)
  /** Succeeds with `Just` the value, or `None` without consuming input when this fails. */
  fun optional(): Parser<Maybe<A>> = narrow(monad.optional(this))

  /**
   * Returns this parser's value at the starting offset, discarding hints on success.
   * Preserves syntax failures and propagates work and depth limit outcomes.
   */
  fun lookAhead(): Parser<A> = Parser(ParserLookahead(this, null))

  /**
   * Succeeds with [Unit] at the starting offset when this parser fails with a syntax error.
   * Success carries no hint. If this parser succeeds, reports [expected] at the starting offset.
   * Propagates work and depth limit outcomes.
   */
  fun notFollowedBy(expected: String): Parser<Unit> = Parser(ParserLookahead(this, expected))

  private val monad = object: ParserMonadPlus {}

  /** Parses this then [other], keeping this value. */
  infix fun <B> keepLeft(other: Parser<B>): Parser<A> = bind { a -> other fmap { a } }
  /** Parses this then [other], keeping the value of [other]. */
  infix fun <B> keepRight(other: Parser<B>): Parser<B> = bind { other }

  /** Reports [name] instead of this parser's expectations when it fails without consuming input; an empty name hides them. */
  infix fun label(name: String): Parser<A> =
    Parser(ParserLabel(this, name))

  /**
   * Runs the parser from the start of [input]; trailing input is allowed.
   * At most eight [parse] or [parseAll] calls may be active on the same thread.
   * Further calls return [ParseResult.DepthLimitExceeded] at offset zero of their input.
   */
  fun parse(input: String): ParseResult<A> = withParseDepth {
    withFreshDeferredDepth { run(input, 0) }
  }

  /**
   * Runs with the given nonnegative [workLimit], also charging any enclosing budgets.
   * Each parser invocation and each character comparison performed by [string] costs one unit.
   */
  fun parse(input: String, workLimit: Int): ParseResult<A> = ParseWork.withLimit(workLimit) { parse(input) }

  /** Runs the parser from the start of [input] and requires it to consume everything. */
  fun parseAll(input: String): ParseResult<A> = (this keepLeft eof()).parse(input)

  /** Requires full consumption within [workLimit] work units, including the end-of-input check. */
  fun parseAll(input: String, workLimit: Int): ParseResult<A> = (this keepLeft eof()).parse(input, workLimit)
}

private typealias EvaluationScope = DeepRecursiveScope<ParserInvocation, ParseResult<Any?>>

private data class ParserInvocation(val operation: ParserCombinator<*>, val position: Int)

private sealed interface ParserOperation<A>
private class ParserPrimitive<A>(val evaluate: (String, Int, ParseWork) -> ParseResult<A>): ParserOperation<A>

private sealed interface ParserCombinator<A>: ParserOperation<A>
private class ParserLabel<A>(val source: Parser<A>, val name: String): ParserCombinator<A>
private class ParserOrElse<A>(val left: Parser<A>, val right: Parser<A>): ParserCombinator<A>
private class ParserMap<A>(val source: K1<Parser.T, *>, val transform: (Any?) -> A): ParserCombinator<A>
private class ParserApply<A>(val source: K1<Parser.T, *>, val argument: (Any?) -> Parser<A>): ParserCombinator<A>
private class ParserLookahead<A>(val source: Parser<*>, val expected: String?): ParserCombinator<A>
private class ParserMany<A>(val child: Parser<A>): ParserCombinator<List<A>>
private class ParserChoice<A>(val alternatives: Array<out Parser<A>>): ParserCombinator<A>

private sealed interface BindFrame
private class ParserBind<A>(val source: K1<Parser.T, *>, val next: (Any?) -> Parser<A>): ParserCombinator<A>, BindFrame
private class BindScope(val diagnostics: ParseDiagnostics): BindFrame

private fun ParseDiagnostics.finishSequence(
  result: ParseResult<Any?>,
): ParseResult<Any?> {
  if (result is ParseResult.Success) record(result.hint)
  return finish(result)
}

private class RepetitionDiagnostics {
  private var position = Int.MIN_VALUE
  private val errors = mutableListOf<ParseError>()

  fun add(error: ParseError?) {
    if (error == null || error.position < position) return
    if (error.position > position) {
      position = error.position
      errors.clear()
    }
    errors.add(error)
  }

  // Later attempts may mutate the expectation sets supplied by earlier attempts.
  fun hint(): ParseError? = when (errors.size) {
    0 -> null
    1 -> errors.single()
    else -> ParseError(position, errors.flatMapTo(linkedSetOf()) { it.expected })
  }
}
