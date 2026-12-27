package com.github.kotlinz.kotlinz.data.parser

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ParseDiagnosticsTest : DescribeSpec({
    describe("ParseDiagnostics.finish") {
        it("should preserve a success hint with no prior diagnostics") {
            val result = ParseResult.Success(Unit, 0, ParseError(0, setOf("digit")))

            ParseDiagnostics().finish(result) shouldBe result
        }

        it("should keep the furthest hint in either order") {
            val earlier = ParseError(1, setOf("digit"))
            val later = ParseError(3, setOf("closing bracket"))

            listOf(earlier to later, later to earlier).forEach { (prior, terminal) ->
                val diagnostics = ParseDiagnostics()
                diagnostics.record(prior)

                diagnostics.finish(ParseResult.Success(Unit, 1, terminal)) shouldBe ParseResult.Success(Unit, 1, later)
            }
        }

        it("should include tied expectations once in encounter order") {
            val diagnostics = ParseDiagnostics()
            diagnostics.record(ParseError(2, setOf("number", "string")))
            val hint = ParseError(2, setOf("string", "boolean"))

            val result = diagnostics.finish(ParseResult.Success(Unit, 2, hint)) as ParseResult.Success
            result.hint?.expected?.toList() shouldBe listOf("number", "string", "boolean")
        }
    }
})
