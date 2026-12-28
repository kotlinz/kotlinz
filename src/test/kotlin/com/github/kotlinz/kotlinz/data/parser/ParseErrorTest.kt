package com.github.kotlinz.kotlinz.data.parser

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ParseErrorTest : DescribeSpec({
    describe("ParseError.describe") {
        it("should report the first column after LF, CR, or CRLF") {
            listOf("\n", "\r", "\r\n").forEach { ending ->
                val prefix = "a$ending"
                val input = prefix + "b"
                val parser = Parser.string(prefix) keepRight Parser.char('x')
                val failure = parser.parse(input) as ParseResult.Failure

                failure.error.position shouldBe prefix.length
                failure.error.describe(input) shouldBe "line 2, column 1: expected 'x'"
            }
        }

        it("should count each mixed line ending once") {
            val prefix = "a\r\nb\nc\rde"
            val error = ParseError(prefix.length, setOf("digit"))

            error.describe(prefix + "x") shouldBe "line 4, column 3: expected digit"
        }
    }

    describe("ParseError.merge") {
        it("should keep only the furthest failure in either order") {
            val earlier = ParseError(1, setOf("digit"))
            val later = ParseError(3, setOf("closing bracket"))

            (earlier merge later) shouldBe later
            (later merge earlier) shouldBe later
        }

        it("should report each expectation once in encounter order on a tie") {
            val first = ParseError(2, setOf("number", "string"))
            val second = ParseError(2, setOf("string", "boolean"))

            (first merge second).describe("[\n?") shouldBe "line 2, column 1: expected number or string or boolean"
        }

        it("should keep a furthest failure even when it has no expectations") {
            val earlier = ParseError(0, setOf("digit"))
            val later = ParseError(1, emptySet())

            (earlier merge later).describe("1") shouldBe "line 1, column 2: expected nothing"
        }
    }
})
