package com.github.kotlinz.kotlinz.data.parser

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ParseDiagnosticsTest : DescribeSpec({
    describe("ParseDiagnostics.finish") {
        it("should preserve a success hint when no diagnostics were recorded") {
            val result = ParseResult.Success(Unit, 0, ParseError(0, setOf("a")))

            ParseDiagnostics().finish(result) shouldBe result
        }

        it("should keep the furthest hint regardless of encounter order") {
            val near = ParseError(1, setOf("near"))
            val far = ParseError(2, setOf("far"))
            val expected = ParseResult.Success(Unit, 0, far)

            listOf(near to far, far to near).forEach { (first, last) ->
                val diagnostics = ParseDiagnostics()
                diagnostics.record(first)
                diagnostics.finish(ParseResult.Success(Unit, 0, last)) shouldBe expected
            }
        }

        it("should merge tied expectations once in encounter order") {
            val diagnostics = ParseDiagnostics()
            diagnostics.record(ParseError(1, setOf("b", "a")))
            val result = diagnostics.finish(ParseResult.Success(Unit, 1, ParseError(1, setOf("a", "c"))))

            (result as ParseResult.Success).hint?.expected?.toList() shouldBe listOf("b", "a", "c")
        }
    }
})
