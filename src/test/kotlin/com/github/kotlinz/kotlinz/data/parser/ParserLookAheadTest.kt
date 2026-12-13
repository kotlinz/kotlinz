package com.github.kotlinz.kotlinz.data.parser

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ParserLookAheadTest : DescribeSpec({
    val a = Parser.char('a')
    val b = Parser.char('b')

    describe("lookAhead") {
        it("returns the parsed value and lets the next parser consume the same input") {
            val parser = a.lookAhead() bind { Parser.char(it) }
            a.lookAhead().run("_a", 1) shouldBe ParseResult.Success('a', 1)
            parser.run("_a", 1) shouldBe ParseResult.Success('a', 2)
        }

        it("preserves the failure offset and expectations for alternatives") {
            val guard = (a keepRight b).lookAhead()
            val error = ParseError(2, setOf("'b'"))
            guard.run("_ac", 1) shouldBe ParseResult.Failure(error)
            (guard orElse a).run("_ac", 1) shouldBe ParseResult.Success('a', 2, error)
        }

        it("discards hints from speculative branches on success") {
            val guard = ((a keepRight b) orElse a).lookAhead()
            (guard keepRight b).parse("ac") shouldBe ParseResult.Failure(ParseError(0, setOf("'b'")))
        }
    }

    describe("notFollowedBy") {
        val guard = (a keepRight b).notFollowedBy("not ab")

        it("succeeds at the starting offset without a hint after a partial match") {
            guard.run("_ac", 1) shouldBe ParseResult.Success(Unit, 1)
            (guard keepRight a).run("_ac", 1) shouldBe ParseResult.Success('a', 2)
        }

        it("reports the supplied expectation at the starting offset after a match") {
            guard.run("_ab", 1) shouldBe ParseResult.Failure(ParseError(1, setOf("not ab")))
        }

        it("propagates deferred recursion exhaustion before consuming input") {
            lateinit var forbidden: Parser<Char>
            forbidden = Parser.defer { (a keepRight forbidden) orElse b }
            val guarded = forbidden.notFollowedBy("forbidden pattern") keepRight Parser.anyChar()
            val input = "a".repeat(64) + "b"
            val exhausted = ParseResult.DepthLimitExceeded(64, 64)

            guarded.parse(input) shouldBe exhausted
            (guarded orElse Parser.anyChar()).parse(input) shouldBe exhausted
            Parser.choice(Parser.empty(), guarded, Parser.anyChar()).parse(input) shouldBe exhausted
            Parser.many(guarded).parse(input) shouldBe exhausted
            (guarded label "guarded character").parse(input) shouldBe exhausted
        }

        it("propagates active parse-call exhaustion") {
            lateinit var forbidden: Parser<Char>
            forbidden = Parser { input, _ -> forbidden.parse(input) }

            (forbidden.notFollowedBy("forbidden pattern") keepRight a).parse("a") shouldBe
                ParseResult.DepthLimitExceeded(0, 8)
        }

        it("propagates fx depth exhaustion") {
            lateinit var forbidden: Parser<Char>
            forbidden = Parser.fx {
                a.bind()
                forbidden.bind()
            }

            (forbidden.notFollowedBy("forbidden pattern") keepRight a).parse("a".repeat(96)) shouldBe
                ParseResult.DepthLimitExceeded(96, 96)
        }

        it("allows an identifier fallback when a keyword has a continuation") {
            val continuation = Parser.satisfy("identifier continuation") { it.isLetterOrDigit() || it == '_' }
            val keyword = Parser.string("let") keepLeft continuation.notFollowedBy("keyword boundary")
            val identifier = Parser.some(continuation) fmap { it.joinToString("") }
            val token = keyword orElse identifier

            keyword.parseAll("let") shouldBe ParseResult.Success("let", 3)
            (token keepLeft Parser.char(' ')).parseAll("let ") shouldBe ParseResult.Success("let", 4)
            token.parseAll("letter") shouldBe
                ParseResult.Success("letter", 6, ParseError(6, setOf("identifier continuation")))
        }
    }

    describe("lookahead composition") {
        it("evaluates 100,000 nested positive lookaheads within the work budget") {
            val parser = (1..100_000).fold(a) { source, _ -> source.lookAhead() }

            parser.parse("a") shouldBe ParseResult.Success('a', 0)
            parser.parse("a", workLimit = 100_001) shouldBe ParseResult.Success('a', 0)
            parser.parse("a", workLimit = 100_000) shouldBe ParseResult.WorkLimitExceeded(0, 100_000)
        }

        it("preserves zero-width results and expectations across deeply mixed lookaheads") {
            val parser = (1..50_000).fold(a.notFollowedBy("not a")) { source, depth ->
                source.lookAhead().notFollowedBy("negative lookahead $depth")
            }

            parser.run("_b", 1) shouldBe ParseResult.Success(Unit, 1)
            parser.run("_a", 1) shouldBe ParseResult.Failure(ParseError(1, setOf("negative lookahead 50000")))
            parser.notFollowedBy("outer guard").run("_b", 1) shouldBe
                ParseResult.Failure(ParseError(1, setOf("outer guard")))
        }

        it("preserves labels and work accounting across nested lookaheads and binds") {
            val depth = 100_000
            val parser = (1..depth).fold(a) { source, layer ->
                (source.lookAhead() bind { Parser.pure(it) }) label "layer $layer"
            }
            val workLimit = depth * 3

            parser.parse("b", workLimit = workLimit + 1) shouldBe
                ParseResult.Failure(ParseError(0, setOf("layer $depth")))
            parser.parse("b", workLimit = workLimit) shouldBe ParseResult.WorkLimitExceeded(0, workLimit)
            parser.parse("a") shouldBe ParseResult.Success('a', 0)
        }

        it("stops many at a zero-width success") {
            Parser.many(a.lookAhead()).run("_a", 1) shouldBe ParseResult.Success(emptyList<Char>(), 1)
            Parser.many(b.notFollowedBy("not b")).run("_a", 1) shouldBe ParseResult.Success(emptyList<Unit>(), 1)
        }

        it("shares the work budget across deeply nested repetitions and lookaheads") {
            val depth = 20_000
            val parser = (1..depth).fold(a.notFollowedBy("not a")) { source, _ ->
                Parser.many(source.lookAhead()).notFollowedBy("repetition")
            }
            val exactLimit = 3 * depth + 2

            parser.parse("b", workLimit = exactLimit - 1) shouldBe ParseResult.WorkLimitExceeded(0, exactLimit - 1)
            parser.parse("b", workLimit = exactLimit) shouldBe ParseResult.Failure(ParseError(0, setOf("repetition")))
        }

        it("charges each wrapper and propagates budget exhaustion through alternatives") {
            val literal = Parser.string("ab")
            val positive = literal.lookAhead()
            val negative = literal.notFollowedBy("not ab")

            positive.parse("ab", workLimit = 1) shouldBe ParseResult.WorkLimitExceeded(0, 1)
            positive.parse("ab", workLimit = 3) shouldBe ParseResult.WorkLimitExceeded(1, 3)
            positive.parse("ab", workLimit = 4) shouldBe ParseResult.Success("ab", 0)
            (negative orElse Parser.pure(Unit)).parse("ac", workLimit = 4) shouldBe ParseResult.WorkLimitExceeded(1, 4)
            negative.parse("ac", workLimit = 4) shouldBe ParseResult.Success(Unit, 0)
        }
    }
})
