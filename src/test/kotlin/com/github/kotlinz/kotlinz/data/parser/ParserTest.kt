package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ParserTest : DescribeSpec({
    describe("Parser") {
        val inputs = listOf("", "a", "ab", "abc", "ba", "aab")
        val observe = { p: K1<Parser.T, *> -> inputs.map { Parser.narrow(p).parse(it) } }
        val a = Parser.char('a')
        val b = Parser.char('b')

        context("as Monad") {
            val law = ObservedMonadLaw(object : ParserMonad {}, observe)
            val f = { c: Char -> Parser.char(c + 1) }
            val g = { c: Char -> Parser.char(c) orElse Parser.pure('z') }

            it("should satisfy laws with a consuming parser") { law.assertSatisfyingMonadLaw('a', a, f, g) }
            it("should satisfy laws with a failing parser") { law.assertSatisfyingMonadLaw('a', Parser.fail("x"), f, g) }
            it("should satisfy laws with pure") { law.assertSatisfyingMonadLaw('a', Parser.pure('a'), f, g) }
        }

        context("deep combinator chains") {
            val size = 100_000
            val increment = Parser.pure { value: Int -> value + 1 }

            it("should evaluate maps within the default and exact work budgets") {
                val parser = (1..size).fold(Parser.pure(0)) { acc, _ -> acc fmap { it + 1 } }

                parser.parse("") shouldBe ParseResult.Success(size, 0)
                parser.parse("", workLimit = size + 1) shouldBe ParseResult.Success(size, 0)
                parser.parse("", workLimit = size) shouldBe ParseResult.WorkLimitExceeded(0, size)
            }

            it("should evaluate applications within the default and exact work budgets") {
                val parser = (1..size).fold(Parser.pure(0)) { acc, _ -> acc ap increment }
                val exactLimit = 3 * size + 1

                parser.parse("") shouldBe ParseResult.Success(size, 0)
                parser.parse("", workLimit = exactLimit) shouldBe ParseResult.Success(size, 0)
                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
            }

            it("should evaluate maps and applications interleaved with lookahead, binds, and alternatives") {
                val unused = Parser<Int> { _, _ -> error("Unexpected fallback invocation") }
                val parser = (1..size).fold(Parser.pure(0)) { acc, _ ->
                    (((acc.lookAhead() fmap { it + 1 }) ap increment) bind { Parser.pure(it + 1) }) orElse unused
                }
                val exactLimit = 8 * size + 1

                parser.parse("") shouldBe ParseResult.Success(3 * size, 0)
                parser.parse("", workLimit = exactLimit) shouldBe ParseResult.Success(3 * size, 0)
                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
            }
        }

        context("ap") {
            val digit = Parser.satisfy("digit") { it in '0'..'9' } fmap { it.digitToInt() }
            val negate = Parser.char('-') fmap { { value: Int -> -value } }

            it("should parse the function before the argument and apply it to the result") {
                (digit ap negate).parse("-7!") shouldBe ParseResult.Success(-7, 2)
            }

            it("should return the function parser's failure without parsing the argument") {
                var argumentCalls = 0
                val argument = digit fmap {
                    argumentCalls++
                    it
                }

                (argument ap negate).parse("7") shouldBe ParseResult.Failure(ParseError(0, setOf("'-'")))
                argumentCalls shouldBe 0
            }

            it("should merge a function parser hint into a failure at the same offset") {
                val sign = negate orElse Parser.pure { value: Int -> value }

                val result = (digit ap sign).parse("x") as ParseResult.Failure
                result.error.position shouldBe 0
                result.error.expected.toList() shouldBe listOf("'-'", "digit")
            }

            it("should retain tied hints in encounter order throughout a deep application chain") {
                val size = 20_000
                val increment = Parser.pure { value: Int -> value + 1 }
                val parser = (1..size).fold(Parser.pure(0)) { argument, index ->
                    val function = Parser.fail<(Int) -> Int>("token $index") orElse increment
                    argument ap function
                }
                val exactLimit = 5 * size + 1

                val result = parser.parse("", workLimit = exactLimit) as ParseResult.Success
                result.value shouldBe size
                result.hint?.position shouldBe 0
                result.hint?.expected?.toList() shouldBe (size downTo 1).map { "token $it" }
                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
            }

            it("should prune a function hint when the argument advances beyond it") {
                val sign = negate orElse Parser.pure { value: Int -> value }

                (digit ap sign).parse("7") shouldBe ParseResult.Success(7, 1)
            }

            it("should propagate work exhaustion from the function parser") {
                (digit ap negate).parse("-7", workLimit = 1) shouldBe ParseResult.WorkLimitExceeded(0, 1)
            }

            it("should charge the argument mapping at the position reached by the function parser") {
                val parser = digit ap negate

                parser.parse("-7", workLimit = 3) shouldBe ParseResult.WorkLimitExceeded(1, 3)
                parser.parse("-7", workLimit = 4) shouldBe ParseResult.WorkLimitExceeded(1, 4)
                parser.parse("-7", workLimit = 5) shouldBe ParseResult.WorkLimitExceeded(1, 5)
                parser.parse("-7", workLimit = 6) shouldBe ParseResult.Success(-7, 2)
            }
        }

        context("as Alternative") {
            val alt = object : ParserMonadPlus {}
            val parsers = listOf(a, b, Parser.string("ab"), Parser.pure('x'), Parser.empty(), Parser.fail("x"))

            it("should satisfy identity laws") {
                parsers.forEach { p ->
                    observe(alt.orElse(alt.empty(), p)) shouldBe observe(p)
                    observe(alt.orElse(p, alt.empty())) shouldBe observe(p)
                }
            }

            it("should satisfy associativity") {
                val (x, y, z) = Triple(Parser.string("ab") fmap { 'x' }, a, Parser.fail<Char>("x") orElse b)
                observe(alt.orElse(alt.orElse(x, y), z)) shouldBe observe(alt.orElse(x, alt.orElse(y, z)))
            }

            it("should reach the first branch of a long left-associated chain within its exact budget") {
                val size = 100_000
                val unused = Parser<Char> { _, _ -> error("Unexpected fallback invocation") }
                val parser = (1..size).fold(a) { acc, _ -> acc orElse unused }

                parser.parse("a", workLimit = size) shouldBe ParseResult.WorkLimitExceeded(0, size)
                parser.parse("a", workLimit = size + 1) shouldBe ParseResult.Success('a', 1)
            }

            it("should evaluate a deep alternating bind and alternative chain within its exact budget") {
                val size = 100_000
                val parser = (1..size).fold(Parser.pure(Unit)) { acc, _ ->
                    (acc bind { Parser.pure(Unit) }) orElse Parser.empty<Unit>()
                }

                parser.parse("") shouldBe ParseResult.Success(Unit, 0)
                parser.parse("", workLimit = 3 * size + 1) shouldBe ParseResult.Success(Unit, 0)
                parser.parse("", workLimit = 3 * size) shouldBe ParseResult.WorkLimitExceeded(0, 3 * size)
            }

            it("should retry mixed branches from their start and merge failures in branch order") {
                val first = a keepRight Parser.fail<Char>("first")
                val second = a keepRight Parser.fail<Char>("second")
                val mixed = ((first orElse b) bind { Parser.pure(it) }) orElse second
                val parser = Parser.char('x') keepRight mixed

                val failure = parser.parse("xa") as ParseResult.Failure
                failure.error.position shouldBe 2
                failure.error.expected.toList() shouldBe listOf("first", "second")

                val fallback = (Parser.char('x') keepRight (mixed orElse a)).parse("xa")
                fallback shouldBe ParseResult.Success('a', 2, failure.error)
            }

            it("should backtrack through a long left-associated chain and retain furthest failures as a hint") {
                val first = a keepRight Parser.fail<Char>("first")
                val last = a keepRight Parser.fail<Char>("last")
                val parser = (1..100_000).fold(first) { acc, _ -> acc orElse b } orElse last orElse Parser.pure('x')

                parser.parse("a") shouldBe ParseResult.Success('x', 0, ParseError(1, setOf("first", "last")))
            }

            it("should merge tied expectations in branch order when a long right-associated chain fails") {
                val parser = (1..100_000).fold(b) { acc, _ -> a orElse acc }

                val result = parser.parse("z")
                result shouldBe ParseResult.Failure(ParseError(0, setOf("'a'", "'b'")))
                (result as ParseResult.Failure).error.expected.toList() shouldBe listOf("'a'", "'b'")
            }

            it("should merge distinct right-associated failures in encounter order within the exact budget") {
                val size = 20_000
                val parser = (1..size).fold(Parser.fail<Unit>("end")) { rest, i ->
                    Parser.fail<Unit>("token $i") orElse rest
                }
                val exactLimit = 2 * size + 1

                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
                val result = parser.parse("", workLimit = exactLimit) as ParseResult.Failure
                result.error.position shouldBe 0
                result.error.expected.toList() shouldBe (size downTo 1).map { "token $it" } + "end"
            }

            it("should merge right-associated failures with the successful fallback's hint") {
                val fallback = Parser.many(a)
                val nearer = Parser.fail<List<Char>>("nearer")
                val first = a keepRight Parser.fail<List<Char>>("first")
                val second = a keepRight Parser.fail<List<Char>>("second")
                val parser = first orElse (nearer orElse (second orElse fallback))

                val result = parser.parse("az") as ParseResult.Success
                result.value shouldBe listOf('a')
                result.position shouldBe 1
                result.hint?.position shouldBe 1
                result.hint?.expected?.toList() shouldBe listOf("first", "second", "'a'")
            }

            it("should preserve the furthest failure without expectations across groupings") {
                val first = a keepRight Parser.fail<Char>("first")
                val empty = Parser.string("ab") keepRight Parser.empty<Char>()
                val fallback = Parser.pure('x')
                val end = Parser.fail<Char>("last")
                val furthest = ParseError(2, emptySet())

                listOf((first orElse empty) orElse fallback, first orElse (empty orElse fallback)).forEach { parser ->
                    parser.parse("ab") shouldBe ParseResult.Success('x', 0, furthest)
                    (parser keepRight end).parse("ab") shouldBe ParseResult.Failure(furthest)
                }
            }

            it("should satisfy MonadPlus left zero") {
                observe(alt.bind({ c: Char -> Parser.pure(c) }, alt.mzero<Char>())) shouldBe observe(alt.mzero<Char>())
            }

            it("should satisfy MonadPlus right zero while preserving failure diagnostics") {
                val zero = alt.mzero<Char>()
                val bound = a bind { zero }

                observe(bound).map { it is ParseResult.Failure } shouldBe
                    observe(zero).map { it is ParseResult.Failure }
                bound.parse("a") shouldBe ParseResult.Failure(ParseError(1, emptySet()))
                zero.parse("a") shouldBe ParseResult.Failure(ParseError(0, emptySet()))
            }
        }

        context("primitives") {
            it("should accept only the exact end offset") {
                val eof = Parser.eof()
                eof.run("abc", 3) shouldBe ParseResult.Success(Unit, 3)
                eof.run("abc", 2) shouldBe ParseResult.Failure(ParseError(2, setOf("end of input")))
                eof.run("abc", 4) shouldBe ParseResult.Failure(ParseError(4, setOf("end of input")))
            }

            it("should parse characters and strings") {
                a.parse("abc") shouldBe ParseResult.Success('a', 1)
                Parser.string("ab").parse("abc") shouldBe ParseResult.Success("ab", 2)
                Parser.anyChar().parse("") shouldBe ParseResult.Failure(ParseError(0, setOf("any character")))
            }

            it("should backtrack after consuming input") {
                val p = (Parser.char('a') keepRight Parser.string("x")) orElse Parser.string("ab")
                p.parse("ab") shouldBe ParseResult.Success("ab", 2)
            }

            it("should repeat with many and some") {
                Parser.many(a).parse("aab") shouldBe ParseResult.Success(listOf('a', 'a'), 2, ParseError(2, setOf("'a'")))
                Parser.many(a).parse("b") shouldBe ParseResult.Success(listOf(), 0, ParseError(0, setOf("'a'")))
                Parser.some(a).parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'")))
                Parser.many(Parser.pure(1)).parse("x") shouldBe ParseResult.Success(listOf(), 0)
            }

            it("should parse separated lists") {
                Parser.sepBy(a, Parser.char(',')).parse("a,a,ab") shouldBe ParseResult.Success(listOf('a', 'a', 'a'), 5, ParseError(5, setOf("','")))
                Parser.sepBy(a, Parser.char(',')).parse("b") shouldBe ParseResult.Success(listOf(), 0, ParseError(0, setOf("'a'")))
            }

            it("should make parsers optional and choose among alternatives") {
                a.optional().parse("b") shouldBe ParseResult.Success(Maybe.None<Char>(), 0, ParseError(0, setOf("'a'")))
                a.optional().parse("a") shouldBe ParseResult.Success(Maybe.Just('a'), 1)
                Parser.choice(a, b).parse("b") shouldBe ParseResult.Success('b', 1)
            }

            it("should require full consumption with parseAll") {
                a.parseAll("ab") shouldBe ParseResult.Failure(ParseError(1, setOf("end of input")))
            }
        }

        context("many") {
            it("should charge a custom parser once per attempt inside a repeated choice") {
                val offsets = mutableListOf<Int>()
                val custom = Parser<Char> { _, position ->
                    offsets.add(position)
                    ParseResult.Failure(ParseError(position, setOf("custom")))
                }
                val parser = Parser.many(Parser.choice(a, custom))

                parser.parse("a", workLimit = 5) shouldBe ParseResult.WorkLimitExceeded(1, 5)
                offsets shouldBe emptyList<Int>()
                parser.parse("a", workLimit = 6) shouldBe
                    ParseResult.Success(listOf('a'), 1, ParseError(1, setOf("'a'", "custom")))
                offsets shouldBe listOf(1)
            }

            it("should parse deeply nested repetition constructed by a bind continuation") {
                val open = Parser.char('(')
                val close = Parser.char(')')
                lateinit var nested: Parser<Char>
                nested = open bind { Parser.many(nested) keepRight close }

                val depth = 20_000
                val input = "(".repeat(depth) + ")".repeat(depth)
                val descentLimit = 4 * depth + 1
                val exactLimit = 7 * depth

                nested.parse(input, workLimit = descentLimit) shouldBe
                    ParseResult.WorkLimitExceeded(depth, descentLimit)
                nested.parse(input, workLimit = exactLimit) shouldBe ParseResult.Success(')', input.length)
            }

            it("should collect a long run of characters") {
                val input = "a".repeat(100_000)

                Parser.many(a).parseAll(input) shouldBe
                    ParseResult.Success(input.toList(), input.length, ParseError(input.length, setOf("'a'")))
            }

            it("should keep distinct expectations in order at the furthest offset") {
                val input = "a".repeat(10_000)
                val p = Parser { text, offset ->
                    when (offset) {
                        0 -> ParseResult.Success('a', 1, ParseError(1, setOf("nearer")))
                        text.length -> ParseResult.Failure(ParseError(offset, setOf("expected at 1", "terminal")))
                        else -> ParseResult.Success('a', offset + 1, ParseError(text.length, setOf("expected at $offset")))
                    }
                }

                val result = Parser.many(p).parseAll(input) as ParseResult.Success

                result.value shouldBe input.toList()
                result.position shouldBe input.length
                result.hint?.position shouldBe input.length
                result.hint?.expected?.toList() shouldBe (1 until input.length).map { "expected at $it" } + "terminal"
            }

            it("should read reused expectations after the final attempt") {
                val expected = linkedSetOf<String>()
                val p = Parser { text, offset ->
                    expected.clear()
                    expected.add("expected at $offset")
                    if (offset < text.length) {
                        ParseResult.Success(text[offset], offset + 1, ParseError(text.length, expected))
                    } else {
                        ParseResult.Failure(ParseError(offset, setOf("terminal")))
                    }
                }

                val result = Parser.many(p).parseAll("ab") as ParseResult.Success

                result.value shouldBe listOf('a', 'b')
                result.position shouldBe 2
                result.hint?.position shouldBe 2
                result.hint?.expected?.toList() shouldBe listOf("expected at 2", "terminal")
            }

            it("should merge the hint of a zero-width success and stop at that offset") {
                val p = Parser { _: String, offset: Int ->
                    when (offset) {
                        1 -> ParseResult.Success('a', 2, ParseError(3, setOf("consuming")))
                        2 -> ParseResult.Success('b', 2, ParseError(3, setOf("zero-width")))
                        else -> error("Unexpected attempt at $offset")
                    }
                }

                val result = Parser.many(p).run("xab", 1) as ParseResult.Success

                result.value shouldBe listOf('a')
                result.position shouldBe 2
                result.hint?.position shouldBe 3
                result.hint?.expected?.toList() shouldBe listOf("consuming", "zero-width")
            }

            it("should keep a success hint beyond the terminal failure") {
                val p = (a keepRight b keepRight a) orElse a

                Parser.many(p).parse("abc") shouldBe
                    ParseResult.Success(listOf('a'), 1, ParseError(2, setOf("'a'")))
            }
        }

        context("sepBy1") {
            val items = Parser.sepBy1(a, Parser.char(','))

            it("should parse a single item or a comma-separated list") {
                (items.parseAll("a") as ParseResult.Success).value shouldBe listOf('a')
                (items.parseAll("a,a") as ParseResult.Success).value shouldBe listOf('a', 'a')
            }

            it("should require an initial item") {
                items.parseAll("") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'")))
            }

            it("should report the missing item after a trailing separator") {
                val input = "a,"
                val result = items.parseAll(input) as ParseResult.Failure

                result.error shouldBe ParseError(2, setOf("'a'"))
                result.error.describe(input) shouldBe "line 1, column 3: expected 'a'"
            }
        }

        context("choice") {
            it("should evaluate 100,000 nested choices with the default and exact work budgets") {
                val depth = 100_000
                val nested = (1..depth).fold(a) { child, _ -> Parser.choice(child, b) }
                val success = ParseResult.Success('a', 1)
                val failure = ParseResult.Failure(ParseError(0, setOf("'a'", "'b'")))

                nested.parse("a") shouldBe success
                nested.parse("c") shouldBe failure
                nested.parse("a", workLimit = depth) shouldBe ParseResult.WorkLimitExceeded(0, depth)
                nested.parse("a", workLimit = depth + 1) shouldBe success
                nested.parse("c", workLimit = 2 * depth) shouldBe ParseResult.WorkLimitExceeded(0, 2 * depth)
                nested.parse("c", workLimit = 2 * depth + 1) shouldBe failure
            }

            it("should stop at the first success among 100,000 alternatives") {
                val unused = Parser<Char> { _, _ -> error("Unexpected alternative") }
                val alternatives = Array(100_000) { unused }
                alternatives[0] = a

                Parser.choice(*alternatives).parse("a") shouldBe ParseResult.Success('a', 1)
            }

            it("should reach the last of 100,000 alternatives") {
                val alternatives = Array(100_000) { a }
                alternatives[alternatives.lastIndex] = b

                Parser.choice(*alternatives).parse("b") shouldBe ParseResult.Success('b', 1)
            }

            it("should report 100,000 distinct expectations in alternative order") {
                val labels = List(100_000) { "alternative $it" }
                val alternatives = labels.map { Parser.fail<Unit>(it) }.toTypedArray()

                val result = Parser.choice(*alternatives).parse("") as ParseResult.Failure
                result.error.position shouldBe 0
                result.error.expected.toList() shouldBe labels
            }

            it("should retain expectations only at the furthest failure and merge ties") {
                val p = Parser.choice(Parser.char('z'), a keepRight b, b, a keepRight Parser.char('c'), a keepRight b)
                val result = p.run("xad", 1) as ParseResult.Failure
                result.error.position shouldBe 2
                result.error.expected.toList() shouldBe listOf("'b'", "'c'")
            }

            it("should snapshot mutable expectations at the first tie for the furthest failure") {
                val expected = linkedSetOf("initial")
                val first = Parser<Char> { _, _ -> ParseResult.Failure(ParseError(1, expected)) }
                val tie = Parser<Char> { _, _ ->
                    expected.add("before tie")
                    ParseResult.Failure(ParseError(1, setOf("tie")))
                }
                val later = Parser<Char> { _, _ ->
                    expected.add("after tie")
                    ParseResult.Failure(ParseError(1, setOf("later")))
                }

                val result = Parser.choice(first, tie, later).parse("a") as ParseResult.Failure
                result.error.expected.toList() shouldBe listOf("initial", "before tie", "tie", "later")
                expected.toList() shouldBe listOf("initial", "before tie", "after tie")
            }

            it("should carry updates to unmerged expectations into a success hint") {
                val expected = linkedSetOf("initial")
                val first = Parser<Char> { _, _ -> ParseResult.Failure(ParseError(1, expected)) }
                val success = Parser<Char> { _, _ ->
                    expected.add("before success")
                    ParseResult.Success('a', 1)
                }

                val result = Parser.choice(first, success).parse("a") as ParseResult.Success
                result.hint?.expected?.toList() shouldBe listOf("initial", "before success")
            }

            it("should merge prior failures with the successful alternative's hint") {
                val p = Parser.choice((a keepRight b) fmap { listOf(it) }, Parser.many(a))
                val result = p.run("xac", 1) as ParseResult.Success
                result shouldBe ParseResult.Success(listOf('a'), 2, ParseError(2, setOf("'b'", "'a'")))
                result.hint?.expected?.toList() shouldBe listOf("'b'", "'a'")
            }

            it("should merge hints from nested choices in branch order") {
                val nested = Parser.choice(Parser.fail<Char>("inner"), Parser.pure('a'))
                val parser = Parser.choice(Parser.fail<Char>("outer"), nested)

                val result = parser.parse("") as ParseResult.Success
                result.value shouldBe 'a'
                result.hint?.expected?.toList() shouldBe listOf("outer", "inner")
            }

            it("should fail without expectations when there are no alternatives") {
                Parser.choice<Char>().run("a", 1) shouldBe ParseResult.Failure(ParseError(1, emptySet()))
            }
        }

        context("work limit") {
            it("should reject negative limits before invoking the parser") {
                val unused = Parser<Char> { _, _ -> error("Unexpected parser invocation") }

                shouldThrow<IllegalArgumentException> {
                    unused.parse("a", workLimit = -1)
                }.message shouldBe "Parser work limit must be nonnegative"
                shouldThrow<IllegalArgumentException> {
                    unused.parseAll("a", workLimit = -1)
                }.message shouldBe "Parser work limit must be nonnegative"
            }

            it("should charge each comparison of a long literal, including the final mismatch") {
                val prefix = "a".repeat(4096)
                val literal = prefix + "b"
                val parser = Parser.char(':') keepRight Parser.string(literal)
                val match = ":$literal!"
                val mismatch = ":${prefix}c"
                val exactLimit = 3 + literal.length

                parser.parse(match, workLimit = 10) shouldBe ParseResult.WorkLimitExceeded(8, 10)
                parser.parse(mismatch, workLimit = 10) shouldBe ParseResult.WorkLimitExceeded(8, 10)
                parser.parse(match, workLimit = exactLimit) shouldBe ParseResult.Success(literal, literal.length + 1)
                parser.parse(mismatch, workLimit = exactLimit - 1) shouldBe
                    ParseResult.WorkLimitExceeded(literal.length, exactLimit - 1)
                parser.parse(mismatch, workLimit = exactLimit) shouldBe
                    ParseResult.Failure(ParseError(1, setOf("\"$literal\"")))
            }

            it("should propagate literal comparison exhaustion instead of trying a fallback") {
                val unused = Parser<String> { _, _ -> error("Unexpected fallback") }
                val parser = Parser.string("a".repeat(4096)) orElse unused

                parser.parse("a".repeat(4095) + "b", workLimit = 10) shouldBe
                    ParseResult.WorkLimitExceeded(8, 10)
            }

            it("should only charge the invocation when no literal comparisons are needed") {
                Parser.string("").parse("", workLimit = 1) shouldBe ParseResult.Success("", 0)
                Parser.string("abc").parse("ab", workLimit = 1) shouldBe
                    ParseResult.Failure(ParseError(0, setOf("\"abc\"")))
            }

            it("should restore the enclosing limit after a nested parse throws") {
                val failure = IllegalStateException("Parser callback failed")
                val throwing = Parser<Char> { _, _ -> throw failure }
                val nested = Parser { input, position ->
                    shouldThrow<IllegalStateException> {
                        throwing.parse(input, workLimit = 1)
                    } shouldBe failure
                    a.run(input, position)
                }

                nested.parse("a", workLimit = 3) shouldBe ParseResult.Success('a', 1)
                nested.parse("a", workLimit = 2) shouldBe ParseResult.WorkLimitExceeded(0, 2)
            }

            it("should charge for inserting an empty alternative") {
                val p = Parser.pure(1)

                p.parse("", workLimit = 1) shouldBe ParseResult.Success(1, 0)
                (Parser.empty<Int>() orElse p).parse("", workLimit = 1) shouldBe ParseResult.WorkLimitExceeded(0, 1)
            }

            it("should reach the first branch at different budgets when alternatives are regrouped") {
                val p = Parser.pure(1)

                (p orElse (p orElse p)).parse("", workLimit = 2) shouldBe ParseResult.Success(1, 0)
                ((p orElse p) orElse p).parse("", workLimit = 2) shouldBe ParseResult.WorkLimitExceeded(0, 2)
            }

            it("should reject nested parse and parseAll with zero work before invoking the parser") {
                val inner = Parser<Char> { _, _ -> error("Unexpected parser invocation") }
                val nestedParse = Parser { input, _ -> inner.parse(input, workLimit = 0) }
                val nestedParseAll = Parser { input, _ -> inner.parseAll(input, workLimit = 0) }

                nestedParse.parse("a", workLimit = 10) shouldBe ParseResult.WorkLimitExceeded(0, 0)
                nestedParseAll.parse("a", workLimit = 10) shouldBe ParseResult.WorkLimitExceeded(0, 0)
            }

            it("should stop nested parse and parseAll at the enclosing limit") {
                val nestedParse = Parser { input, _ -> a.parse(input, workLimit = 10) }
                val nestedParseAll = Parser { input, _ -> a.parseAll(input, workLimit = 10) }

                nestedParse.parse("a", workLimit = 1) shouldBe ParseResult.WorkLimitExceeded(0, 1)
                nestedParseAll.parse("a", workLimit = 2) shouldBe ParseResult.WorkLimitExceeded(0, 2)
            }

            it("should count nested invocations against the enclosing budget after restoring it") {
                val nested = Parser { input, position ->
                    a.parse(input, workLimit = 1) shouldBe ParseResult.Success('a', 1)
                    b.run(input, position + 1)
                }

                nested.parse("ab", workLimit = 2) shouldBe ParseResult.WorkLimitExceeded(1, 2)
                nested.parse("ab", workLimit = 3) shouldBe ParseResult.Success('b', 2)
            }

            it("should stop choice after merging tied failures when the budget is exhausted") {
                var fallbackCalls = 0
                val fallback = Parser<Char> { _, position ->
                    fallbackCalls++
                    ParseResult.Success('z', position)
                }
                val p = Parser.choice(a, b, fallback)

                p.parse("z", workLimit = 3) shouldBe ParseResult.WorkLimitExceeded(0, 3)
                fallbackCalls shouldBe 0
                p.parse("z", workLimit = 4) shouldBe ParseResult.Success('z', 0, ParseError(0, setOf("'a'", "'b'")))
                fallbackCalls shouldBe 1
            }

            it("should share the invocation budget across overlapping recursive alternatives") {
                var invocations = 0
                lateinit var rule: Parser<Char>
                val branch = a keepRight Parser.defer { rule }
                val alternatives = Parser.choice(branch, branch)
                rule = Parser { input, position ->
                    invocations++
                    alternatives.run(input, position)
                }

                rule.parse("aax", workLimit = 20) shouldBe ParseResult.WorkLimitExceeded(2, 20)
                invocations shouldBe 4
                rule.parse("aax") shouldBe ParseResult.Failure(ParseError(2, setOf("'a'")))
                invocations shouldBe 11
            }

            it("should propagate exhaustion through repetition, labeling, and fallback") {
                val unused = Parser<List<Char>> { _, _ -> error("Unexpected fallback") }
                val repeated = (Parser.many(a) label "letters") orElse unused

                repeated.parse("aaa", workLimit = 5) shouldBe ParseResult.WorkLimitExceeded(2, 5)
            }

            it("should retain values and hints when all invocations fit in the budget") {
                val p = (b orElse a) keepLeft Parser.many(b)

                p.parseAll("ab", workLimit = 11) shouldBe
                    ParseResult.Success('a', 2, ParseError(2, setOf("'b'")))
                p.parseAll("ab", workLimit = 10) shouldBe ParseResult.WorkLimitExceeded(2, 10)
            }
        }

        context("errors") {
            it("should report the furthest failure") {
                val p = (a keepRight a keepRight b) orElse (a keepRight b)
                p.parse("aac") shouldBe ParseResult.Failure(ParseError(2, setOf("'b'")))
            }

            it("should merge expectations at the same position") {
                (a orElse b).parse("c") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'", "'b'")))
            }

            it("should merge hints from a stopped repetition into the next failure") {
                (Parser.many(a) keepLeft b).parse("aac") shouldBe ParseResult.Failure(ParseError(2, setOf("'a'", "'b'")))
            }

            it("should relabel or hide expectations without consumption") {
                (a label "letter a").parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("letter a")))
                (Parser.many(a label "") keepLeft b).parse("c") shouldBe ParseResult.Failure(ParseError(0, setOf("'b'")))
                ((a keepRight b) label "ab").parse("ac") shouldBe ParseResult.Failure(ParseError(1, setOf("'b'")))
            }

            it("should parse and relabel through 100,000 consecutive labels") {
                val depth = 100_000
                val parser = (1..depth).fold(a) { current, index -> current label "label $index" }

                parser.parse("a") shouldBe ParseResult.Success('a', 1)
                parser.parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("label $depth")))
                parser.parse("a", workLimit = 1) shouldBe ParseResult.WorkLimitExceeded(0, 1)
                parser.parse("a", workLimit = depth) shouldBe ParseResult.WorkLimitExceeded(0, depth)
                parser.parse("a", workLimit = depth + 1) shouldBe ParseResult.Success('a', 1)
            }

            it("should parse and relabel through 100,000 alternating labels and binds") {
                val depth = 100_000
                val parser = (1..depth).fold(a) { current, index ->
                    (current bind { Parser.pure(it) }) label "layer $index"
                }
                val failure = ParseResult.Failure(ParseError(0, setOf("layer $depth")))

                parser.parse("a") shouldBe ParseResult.Success('a', 1)
                parser.parse("b") shouldBe failure
                parser.parse("b", 2 * depth) shouldBe ParseResult.WorkLimitExceeded(0, 2 * depth)
                parser.parse("b", 2 * depth + 1) shouldBe failure
            }

            it("should preserve failures past the start of a deeply labelled parser") {
                val depth = 100_000
                val parser = (1..depth).fold(a keepRight b) { current, _ -> current label "pair" }

                parser.parse("ac") shouldBe ParseResult.Failure(ParseError(1, setOf("'b'")))
                parser.parse("ac", workLimit = depth + 2) shouldBe ParseResult.WorkLimitExceeded(1, depth + 2)
            }

            it("should apply nested labels from the inside out when hiding hints") {
                val hidden = (a.optional() label "") label "prefix"
                val visible = (a.optional() label "inner") label "prefix"

                (hidden keepRight b).parse("c") shouldBe ParseResult.Failure(ParseError(0, setOf("'b'")))
                (visible keepRight b).parse("c") shouldBe ParseResult.Failure(ParseError(0, setOf("prefix", "'b'")))
            }

            it("should relabel the hint from an absent optional token") {
                val parser = (a.optional() label "prefix") keepRight b

                parser.parseAll("c") shouldBe ParseResult.Failure(ParseError(0, setOf("prefix", "'b'")))
            }

            it("should preserve a repetition hint beyond the labelled parser's start") {
                val parser = Parser.many(a) label "letters"

                parser.parseAll("ac") shouldBe ParseResult.Failure(ParseError(1, setOf("'a'", "end of input")))
            }

            it("should describe a failure with hidden expectations at the start of a line") {
                val input = "a\n"
                val parser = Parser.string(input) keepRight (b label "")
                val result = parser.parseAll(input) as ParseResult.Failure

                result.error.describe(input) shouldBe "line 2, column 1: expected nothing"
            }

            it("should describe errors with line and column") {
                ParseError(4, setOf("'a'", "'b'")).describe("xy\nzw") shouldBe "line 2, column 2: expected 'a' or 'b'"
            }

            it("should describe a failure at the maximum starting offset without overflowing the column") {
                val result = Parser.anyChar().run("", Int.MAX_VALUE) as ParseResult.Failure

                result.error.describe("") shouldBe "line 1, column 2147483648: expected any character"
            }

            it("should describe a failure at a negative starting offset") {
                val input = "a"
                val result = Parser.char('a').run(input, -2) as ParseResult.Failure

                result.error.describe(input) shouldBe "invalid offset -2: expected 'a'"
            }
        }

        context("deferred recursion across parse runs") {
            val inner = Parser.defer { Parser.char('x') }
            val depthLimit = ParseResult.DepthLimitExceeded(0, 64)
            val atDepthLimit = { parser: Parser<Char> ->
                (1..64).fold(parser) { nested, _ -> Parser.defer { nested } }
            }

            it("should propagate depth exhaustion through maps and both sides of an application") {
                val exhausted = atDepthLimit(inner)
                val identity = Parser.pure { value: Char -> value }
                val unexpected = Parser<Char> { _, _ -> error("Unexpected argument invocation") }

                exhausted.fmap<Char> { error("Unexpected transform invocation") }.parse("x") shouldBe depthLimit
                (exhausted ap identity).parse("x") shouldBe depthLimit
                (unexpected ap (exhausted fmap { { _: Char -> it } })).parse("x") shouldBe depthLimit
            }

            it("should give nested parse and parseAll calls their own depth budget") {
                val outer = atDepthLimit(Parser { input, position ->
                    inner.parse(input) shouldBe ParseResult.Success('x', 1)
                    inner.parse(input, workLimit = 2) shouldBe ParseResult.Success('x', 1)
                    inner.parseAll(input) shouldBe ParseResult.Success('x', 1)
                    val result = inner.parseAll(input, workLimit = 10)
                    inner.run(input, position) shouldBe depthLimit
                    result
                })

                outer.parseAll("x") shouldBe inner.parseAll("x")
            }

            it("should restore the enclosing depth after a nested parse throws") {
                val problem = IllegalStateException("parser callback failed")
                val throwing = Parser.defer { Parser<Char> { _, _ -> throw problem } }
                val outer = atDepthLimit(Parser { input, position ->
                    shouldThrow<IllegalStateException> { throwing.parseAll(input) } shouldBe problem
                    inner.run(input, position)
                })

                outer.parse("x") shouldBe depthLimit
                inner.parseAll("x") shouldBe ParseResult.Success('x', 1)
            }
        }

        context("nested parse calls") {
            val problem = IllegalStateException("parser callback failed")
            fun embeddedParser(): Parser<Char> = Parser { input, position ->
                when {
                    input.startsWith("[", position) && input.endsWith("]") -> {
                        val content = input.substring(position + 1, input.lastIndex)
                        when (val result = embeddedParser().parseAll(content)) {
                            is ParseResult.Success -> ParseResult.Success(result.value, input.length)
                            else -> result
                        }
                    }
                    input == "!" -> throw problem
                    else -> Parser.char('x').run(input, position)
                }
            }
            val embedded = embeddedParser()
            val supported = "[".repeat(7) + "x" + "]".repeat(7)
            val success = ParseResult.Success('x', supported.length)

            it("should return a depth limit outcome for excessive embedded nesting") {
                val input = "[".repeat(2_000) + "x" + "]".repeat(2_000)

                embedded.parseAll(input) shouldBe ParseResult.DepthLimitExceeded(0, 8)
                embedded.parseAll(supported) shouldBe success
            }

            it("should restore the active call count after success and exceptions") {
                embedded.parseAll(supported) shouldBe success
                embedded.parseAll(supported) shouldBe success
                shouldThrow<IllegalStateException> {
                    embedded.parseAll(supported.replace('x', '!'))
                } shouldBe problem
                embedded.parseAll(supported) shouldBe success
            }
        }

        val digit = Parser.satisfy("digit") { it.isDigit() }
        val number = Parser.some(digit) bind { digits ->
            digits.joinToString("").toIntOrNull()?.let { Parser.pure(it) } ?: Parser.fail("integer in 0..${Int.MAX_VALUE}")
        }

        context("integer lists") {
            val list = Parser.char('[') keepRight Parser.sepBy(number, Parser.char(',')) keepLeft Parser.char(']')

            it("should accept the largest Int in a list") {
                (list.parseAll("[1,2147483647,3]") as ParseResult.Success).value shouldBe listOf(1, Int.MAX_VALUE, 3)
            }

            it("should report out-of-range literals in a list") {
                val expected = setOf("digit", "integer in 0..2147483647")
                list.parseAll("[2147483648]") shouldBe ParseResult.Failure(ParseError(11, expected))
                list.parseAll("[1,2147483648]") shouldBe ParseResult.Failure(ParseError(13, expected))
            }
        }

        context("recursive expressions") {
            lateinit var expr: Parser<Int>
            val atom = number orElse (Parser.char('(') keepRight Parser.defer { expr } keepLeft Parser.char(')'))
            expr = Parser.fx {
                val head = atom.bind()
                val tail = Parser.many(Parser.char('+') keepRight atom).bind()
                val total = head.toLong() + tail.sumOf { it.toLong() }
                if (total > Int.MAX_VALUE) Parser.fail<Int>("a sum in Int range").bind() else total.toInt()
            }

            it("should accept a sum equal to Int.MAX_VALUE") {
                val result = expr.parseAll("2147483646+1") as ParseResult.Success
                result.value shouldBe Int.MAX_VALUE
            }

            it("should report sums above Int.MAX_VALUE as parse failures") {
                listOf("2147483647+1", "0+2147483647+2147483647+2", "1+(2147483647+1)").forEach { input ->
                    val result = expr.parseAll(input) as ParseResult.Failure
                    result.error.position shouldBe input.trimEnd(')').length
                    result.error.expected.contains("a sum in Int range") shouldBe true
                }
            }

            it("should report an out-of-range literal as a parse failure") {
                val result = expr.parseAll("2147483648") as ParseResult.Failure
                result.error.expected.contains("integer in 0..${Int.MAX_VALUE}") shouldBe true
            }

            it("should check the range of nested integer literals") {
                (expr.parseAll("(2147483647)") as ParseResult.Success).value shouldBe Int.MAX_VALUE
                expr.parseAll("(2147483648)") shouldBe
                    ParseResult.Failure(ParseError(11, setOf("digit", "integer in 0..2147483647")))
            }

            it("should report a depth limit outcome at the deferred depth limit") {
                val input = "(".repeat(10_000) + "1" + ")".repeat(10_000)
                expr.parseAll(input) shouldBe ParseResult.DepthLimitExceeded(65, 64)
            }

            it("should parse expressions at the supported depth boundary") {
                val input = "(".repeat(64) + "1" + ")".repeat(64)
                expr.parseAll(input) shouldBe ParseResult.Success(1, input.length, ParseError(input.length, setOf("'+'")))
            }

            it("should parse nested expressions and reset depth between sibling calls") {
                val input = List(100) { "((2+3))" }.joinToString("+")
                (expr.parseAll(input) as ParseResult.Success).value shouldBe 500
            }

            it("should preserve error positions and backtrack after a malformed nested expression") {
                val input = "1+(2+"
                val error = ParseError(5, setOf("digit", "'('"))
                expr.parseAll(input) shouldBe ParseResult.Failure(error)
                val fallback = Parser.string(input) fmap { 42 }
                ((expr keepLeft Parser.eof()) orElse fallback).parseAll(input) shouldBe ParseResult.Success(42, 5, error)
            }
        }

        context("left-associated binds") {
            it("should parse a 100,000-step chain and charge each invocation in order") {
                val size = 100_000
                val token = Parser.char('a').fmap { Unit }
                val parser = (1..size).fold(Parser.pure(Unit)) { acc, _ -> acc keepRight token }
                val input = "a".repeat(size)
                val exactLimit = 3 * size + 1

                parser.parse(input) shouldBe ParseResult.Success(Unit, size)
                parser.parse(input, workLimit = size) shouldBe ParseResult.WorkLimitExceeded(0, size)
                parser.parse(input, workLimit = exactLimit - 1) shouldBe
                    ParseResult.WorkLimitExceeded(size - 1, exactLimit - 1)
                parser.parse(input, workLimit = exactLimit) shouldBe ParseResult.Success(Unit, size)
            }

            it("should accumulate many tied hints within the same invocation budget") {
                val expectations = (1..20_000).map { "token $it" }
                val parser = expectations.fold(Parser.pure(Unit)) { acc, expected ->
                    acc keepRight (Parser.fail<Unit>(expected) orElse Parser.pure(Unit))
                }
                val exactLimit = 4 * expectations.size + 1

                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
                val success = parser.parse("", workLimit = exactLimit) as ParseResult.Success
                success.position shouldBe 0
                success.hint?.position shouldBe 0
                success.hint?.expected?.toList() shouldBe expectations

                val failure = (parser keepRight Parser.fail<Unit>("terminal")).parse("") as ParseResult.Failure
                failure.error.expected.toList() shouldBe expectations + "terminal"
                (parser keepRight a).parse("a", workLimit = exactLimit + 2) shouldBe ParseResult.Success('a', 1)
            }

            it("should discard eclipsed hints before merging a later failure") {
                val hinted = Parser.fail<Unit>("eclipsed") orElse Parser.pure(Unit)
                val backdatedFailure = Parser<Unit> { _, _ -> ParseResult.Failure(ParseError(0, setOf("terminal"))) }

                val expected = ParseResult.Failure(ParseError(0, setOf("terminal")))
                ((hinted keepRight a) keepRight backdatedFailure).parse("a") shouldBe expected
                Parser.fx {
                    hinted.bind()
                    a.bind()
                    backdatedFailure.bind()
                }.parse("a") shouldBe expected
            }

            it("should merge hints in bind order and skip continuations after failure") {
                val first = Parser.fail<Unit>("first") orElse Parser.pure(Unit)
                val second = Parser.fail<Unit>("second") orElse Parser.pure(Unit)
                val prefix = (a keepRight first) keepRight second
                val parser: Parser<Char> = (prefix keepRight b) bind { error("Unexpected continuation") }

                prefix.run("xab", 1) shouldBe ParseResult.Success(Unit, 2, ParseError(2, setOf("first", "second")))
                (prefix keepRight b).run("xab", 1) shouldBe ParseResult.Success('b', 3)
                val failure = parser.run("xac", 1) as ParseResult.Failure
                failure.error.position shouldBe 2
                failure.error.expected.toList() shouldBe listOf("first", "second", "'b'")
            }
        }

        context("right-associated binds") {
            it("should collect many tied expectations in encounter order within the same work budget") {
                val expectations = (1..20_000).map { "token $it" }
                val parser = (expectations + expectations.first()).asReversed()
                    .fold(Parser.fail<Unit>("end")) { rest, expected ->
                        (Parser.fail<Unit>(expected) orElse Parser.pure(Unit)) keepRight rest
                    }
                val exactLimit = 4 * (expectations.size + 1) + 1

                parser.parse("", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
                val result = parser.parse("", workLimit = exactLimit) as ParseResult.Failure
                result.error.position shouldBe 0
                result.error.expected.toList() shouldBe expectations + "end"
            }

            it("should discard eclipsed hints within a nested continuation scope") {
                val outer = Parser.fail<Unit>("outer") orElse Parser.pure(Unit)
                val inner = Parser.fail<Unit>("inner") orElse Parser.pure(Unit)
                val backdatedFailure = Parser<Unit> { _, _ -> ParseResult.Failure(ParseError(0, setOf("terminal"))) }
                val parser = outer keepRight ((inner keepRight a) keepRight backdatedFailure)

                val result = parser.parse("a") as ParseResult.Failure
                result.error.position shouldBe 0
                result.error.expected.toList() shouldBe listOf("outer", "terminal")
            }

            it("should parse a 100,000-token chain and charge each invocation in order") {
                val size = 100_000
                val token = Parser.char('a')
                val parser = (1..size).fold(Parser.pure(Unit)) { rest, _ -> token keepRight rest }
                val input = "a".repeat(size)
                val exactLimit = 2 * size + 1

                parser.parse(input) shouldBe ParseResult.Success(Unit, size)
                parser.parse(input, workLimit = size) shouldBe ParseResult.WorkLimitExceeded(size / 2, size)
                parser.parse(input, workLimit = exactLimit - 1) shouldBe
                    ParseResult.WorkLimitExceeded(size, exactLimit - 1)
                parser.parse(input, workLimit = exactLimit) shouldBe ParseResult.Success(Unit, size)
            }

            it("should merge nested continuation hints before resuming the enclosing bind") {
                val first = Parser.fail<Unit>("first") orElse Parser.pure(Unit)
                val second = Parser.fail<Unit>("second") orElse Parser.pure(Unit)
                val prefix = a keepRight (first keepRight second)
                val parser = prefix keepRight b

                prefix.run("xab", 1) shouldBe ParseResult.Success(Unit, 2, ParseError(2, setOf("first", "second")))
                parser.run("xab", 1) shouldBe ParseResult.Success('b', 3)
                val failure = parser.run("xac", 1) as ParseResult.Failure
                failure.error.position shouldBe 2
                failure.error.expected.toList() shouldBe listOf("first", "second", "'b'")
            }
        }

        context("fx") {
            it("should share fx depth across public calls and restore it after an exception") {
                val problem = IllegalStateException("fx callback failed")
                val throwing = Parser.fx<Char> { throw problem }
                val nested = (1..96).fold(a) { child, _ -> Parser.fx { child.bind() } }
                val inner = Parser.char('x') keepRight nested
                val outer = Parser.fx {
                    inner.parseAll("xa")
                }

                outer.parse("") shouldBe ParseResult.Success(ParseResult.DepthLimitExceeded(1, 96), 0)
                shouldThrow<IllegalStateException> { throwing.parse("a") } shouldBe problem
                inner.parseAll("xa") shouldBe ParseResult.Success('a', 2)
            }

            it("should bound recursive binds and unwind every active block at the depth limit") {
                var started = 0
                var cleaned = 0
                val open = Parser.char('(')
                val close = Parser.char(')')
                val head = open orElse Parser.char('x')
                lateinit var nested: Parser<Int>
                nested = Parser.fx {
                    started++
                    try {
                        if (head.bind() == '(') {
                            val inner = nested.bind()
                            close.bind()
                            inner + 1
                        } else {
                            0
                        }
                    } finally {
                        cleaned++
                    }
                }

                val deep = "(".repeat(10_000) + "x" + ")".repeat(10_000)
                nested.parse(deep) shouldBe ParseResult.DepthLimitExceeded(96, 96)
                started shouldBe 96
                cleaned shouldBe started
                val boundary = "(".repeat(95) + "x" + ")".repeat(95)
                nested.parse(boundary) shouldBe ParseResult.Success(95, boundary.length)
                nested.parse("(x") shouldBe ParseResult.Failure(ParseError(2, setOf("')'")))
                nested.parse("(x)", workLimit = 7) shouldBe ParseResult.WorkLimitExceeded(2, 7)
                nested.parse("(x)", workLimit = 8) shouldBe ParseResult.Success(1, 3)
                cleaned shouldBe started
            }

            it("should propagate an enclosing evaluation's abort through a nested parser") {
                val parser = Parser.fx {
                    try {
                        a.bind()
                    } catch (failure: Throwable) {
                        Parser.fx<Char> { throw failure }.parse("")
                        error("Nested parser swallowed the abort")
                    }
                }

                parser.parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'")))
            }

            it("should preserve the original failure when a finalizer tries to bind") {
                var cleaned = 0
                val unexpected = Parser<Char> { _, _ -> error("Unexpected bind during unwinding") }
                val parser = Parser.fx {
                    try {
                        a.bind()
                    } finally {
                        cleaned++
                        unexpected.bind()
                    }
                }

                parser.parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'")))
                cleaned shouldBe 1
            }

            it("should unwind a failed bind past an exception handler") {
                var cleaned = 0
                val parser = Parser.fx {
                    try {
                        a.bind()
                    } catch (_: Exception) {
                        error("Unexpected exception handler")
                    } finally {
                        cleaned++
                    }
                }

                parser.parse("b") shouldBe ParseResult.Failure(ParseError(0, setOf("'a'")))
                cleaned shouldBe 1
            }

            it("should unwind once on work exhaustion without continuing or trying a fallback") {
                var cleaned = 0
                val fallback = Parser<Char> { _, _ -> error("Unexpected fallback") }
                val parser = Parser.fx {
                    try {
                        (b orElse a).bind()
                        b.bind().also { error("Unexpected continuation") }
                    } catch (_: Exception) {
                        error("Unexpected exception handler")
                    } finally {
                        cleaned++
                    }
                } orElse fallback

                parser.parse("ab", workLimit = 5) shouldBe ParseResult.WorkLimitExceeded(1, 5)
                cleaned shouldBe 1
            }

            it("should unwind a failed bind before trying a fallback") {
                var cleaned = 0
                val parser = Parser.fx {
                    try {
                        a.bind().also { error("Unexpected continuation") }
                    } finally {
                        cleaned++
                    }
                }
                val fallback = Parser { input, position ->
                    cleaned shouldBe 1
                    ParseResult.Success(input[position], position + 1)
                }

                (parser orElse fallback).parse("b") shouldBe ParseResult.Success('b', 1)
                cleaned shouldBe 1
            }

            it("should sequence parsers") {
                val pair = Parser.fx { Pair(a.bind(), b.bind()) }
                pair.parse("ab") shouldBe ParseResult.Success(Pair('a', 'b'), 2)
                pair.parse("aa") shouldBe ParseResult.Failure(ParseError(1, setOf("'b'")))
            }

            it("should catch the original parser exception at bind and continue parsing") {
                val failure = IllegalStateException("predicate failed")
                val token = Parser.satisfy("letter") { throw failure }
                val parser = Parser.fx {
                    a.bind()
                    try {
                        token.bind()
                    } catch (caught: IllegalStateException) {
                        (caught === failure) shouldBe true
                        b.bind()
                    }
                }

                parser.parse("ab") shouldBe ParseResult.Success('b', 2)
            }

            it("should run finally once before rethrowing an uncaught parser exception") {
                val failure = IllegalStateException("predicate failed")
                val token = Parser.satisfy("letter") { throw failure }
                var cleaned = 0
                val parser = Parser.fx {
                    try {
                        token.bind()
                    } finally {
                        cleaned++
                    }
                }

                val caught = shouldThrow<IllegalStateException> { parser.parse("a") }
                (caught === failure) shouldBe true
                cleaned shouldBe 1
            }

            it("should parse long flat input with sequential binds") {
                val size = 50_000
                val count = Parser.fx {
                    var total = 0
                    repeat(size) {
                        total += a.bind().code
                    }
                    total
                }
                count.parseAll("a".repeat(size)) shouldBe ParseResult.Success(size * 'a'.code, size)
            }

            it("should short-circuit and merge diagnostics at a failing token after many binds") {
                val offset = 50_000
                val firstHint = Parser.fail<Unit>("first hint") orElse Parser.pure(Unit)
                val secondHint = Parser.fail<Unit>("second hint") orElse Parser.pure(Unit)
                var continued = false
                var cleaned = 0
                val parser = Parser.fx {
                    repeat(offset) { a.bind() }
                    firstHint.bind()
                    secondHint.bind()
                    try {
                        b.bind()
                        continued = true
                    } finally {
                        cleaned++
                    }
                }

                val result = parser.parse("a".repeat(offset) + "c")
                result shouldBe ParseResult.Failure(ParseError(offset, setOf("first hint", "second hint", "'b'")))
                (result as ParseResult.Failure).error.expected.toList() shouldBe listOf("first hint", "second hint", "'b'")
                continued shouldBe false
                cleaned shouldBe 1
            }

            it("should keep only the furthest diagnostic after many advancing hints") {
                val size = 50_000
                val token = Parser { _: String, position: Int ->
                    ParseResult.Success(Unit, position + 1, ParseError(position + 1, setOf("token ${position + 1}")))
                }
                val parser = Parser.fx { repeat(size) { token.bind() } }

                parser.parse("a".repeat(size)) shouldBe ParseResult.Success(Unit, size, ParseError(size, setOf("token $size")))
            }

            it("should merge only furthest hints and terminal failures in encounter order") {
                fun hint(offset: Int, vararg expected: String) = Parser { _: String, position: Int ->
                    ParseResult.Success(Unit, position, ParseError(offset, expected.toSet()))
                }
                fun withHints(last: Parser<Unit>) = Parser.fx {
                    hint(1, "superseded").bind()
                    hint(2, "first", "shared").bind()
                    hint(0, "earlier").bind()
                    hint(2, "shared", "second").bind()
                    a.bind()
                    last.bind()
                }
                fun failureAt(offset: Int) = Parser<Unit> { _, _ ->
                    ParseResult.Failure(ParseError(offset, linkedSetOf("shared", "terminal")))
                }

                val success = withHints(Parser.pure(Unit)).parse("ab") as ParseResult.Success
                success.hint?.position shouldBe 2
                success.hint?.expected?.toList() shouldBe listOf("first", "shared", "second")
                val earlier = withHints(failureAt(1)).parse("ab") as ParseResult.Failure
                earlier.error.position shouldBe 2
                earlier.error.expected.toList() shouldBe listOf("first", "shared", "second")
                val tied = withHints(failureAt(2)).parse("ab") as ParseResult.Failure
                tied.error.position shouldBe 2
                tied.error.expected.toList() shouldBe listOf("first", "shared", "second", "terminal")
                withHints(failureAt(3)).parse("abc") shouldBe ParseResult.Failure(ParseError(3, setOf("shared", "terminal")))
            }

            it("should keep many tied expectations in bind order on success and failure") {
                val offset = 20_000
                val expectations = List(offset) { "token $it" }
                val token = Parser { _: String, position: Int ->
                    ParseResult.Success(Unit, position + 1, ParseError(offset, setOf(expectations[position])))
                }
                val parser = Parser.fx { repeat(offset) { token.bind() } }
                val input = "a".repeat(offset)

                val success = parser.parse(input) as ParseResult.Success
                success.position shouldBe offset
                success.hint?.position shouldBe offset
                success.hint?.expected?.toList() shouldBe expectations

                val failing = Parser.fx {
                    repeat(offset) { token.bind() }
                    Parser.empty<Unit>().bind()
                }
                val failure = failing.parse(input) as ParseResult.Failure
                failure.error.position shouldBe offset
                failure.error.expected.toList() shouldBe expectations
                failing.parse(input, workLimit = offset + 1) shouldBe ParseResult.WorkLimitExceeded(offset, offset + 1)
            }

            it("should be reusable under repetition and backtracking") {
                val pair = Parser.fx { "${a.bind()}${b.bind()}" }
                (Parser.many(pair) keepLeft Parser.char('a')).parse("ababa") shouldBe ParseResult.Success(listOf("ab", "ab"), 5, ParseError(5, setOf("'b'")))
            }
        }
    }
})
