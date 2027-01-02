package com.github.kotlinz.kotlinz.data.eval

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EvalCompositionTest : DescribeSpec({
    describe("Eval composition") {
        it("should retry a failed bind without recomputing the source") {
            var reads = 0
            var attempts = 0
            val result = Eval.later { ++reads } bind { value ->
                if (++attempts == 1) error("transient")
                Eval.pure(value + 10)
            }

            reads shouldBe 0
            attempts shouldBe 0
            shouldThrow<IllegalStateException> { result.value }.message shouldBe "transient"
            result.value shouldBe 11
            result.value shouldBe 11
            reads shouldBe 1
            attempts shouldBe 2
        }

        it("should defer and memoize function application") {
            var calls = 0
            val result = Eval.now(7) ap Eval.pure { value: Int ->
                calls++
                value * 2
            }

            calls shouldBe 0
            result.value shouldBe 14
            result.value shouldBe 14
            calls shouldBe 1
        }

        it("should leave the argument unevaluated when ap cannot obtain the function") {
            var reads = 0
            val argument = Eval.later { ++reads }
            val function = Eval.later<(Int) -> Int> { error("missing function") }
            val result = argument ap function

            shouldThrow<IllegalStateException> { result.value }.message shouldBe "missing function"
            reads shouldBe 0
        }

        it("should share the original computation across duplicate and join") {
            var reads = 0
            val source = Eval.later { ++reads }
            val nested = source.duplicate()
            val inner = Eval.narrow(nested.value)
            val flattened = Eval.join(nested)

            reads shouldBe 0
            flattened.value shouldBe 1
            inner.value shouldBe 1
            source.value shouldBe 1
            reads shouldBe 1
        }
    }
})
