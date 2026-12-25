package com.github.kotlinz.kotlinz.data.eval

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EvalLiftTest : DescribeSpec({
    describe("Eval lifting") {
        it("should share the input but memoize each liftA and liftM result independently") {
            var reads = 0
            var calls = 0
            val input = Eval.later { ++reads }
            val transform = { value: Int -> value to ++calls }
            val applicative = Eval.liftA(transform)(input)
            val monadic = Eval.narrow(Eval.liftM(transform)(input))

            reads shouldBe 0
            calls shouldBe 0
            applicative.value shouldBe (1 to 1)
            applicative.value shouldBe (1 to 1)
            monadic.value shouldBe (1 to 2)
            monadic.value shouldBe (1 to 2)
        }

        it("should defer both arguments of liftA2 and liftM2 and evaluate them left to right") {
            var reads = 0
            fun first() = Eval.later { "first${++reads}" }
            fun second() = Eval.later { "second${++reads}" }
            val pair = { a: String, b: String -> a to b }
            val applicative = Eval.liftA2(pair)(first(), second())
            val monadic = Eval.narrow(Eval.liftM2(pair)(first(), second()))

            reads shouldBe 0
            applicative.value shouldBe ("first1" to "second2")
            monadic.value shouldBe ("first3" to "second4")
        }

        val digits = { a: Int, b: Int, c: Int -> "$a$b$c" }
        listOf("liftA3" to Eval.liftA3(digits), "liftM3" to Eval.liftM3(digits)).forEach { (name, lift) ->
            it("should retry the failed argument of $name before evaluating the remaining input") {
                var attempts = 0
                val events = mutableListOf<String>()
                val first = Eval.later { events.add("first"); 1 }
                val second = Eval.later {
                    events.add("second")
                    if (++attempts == 1) error("second argument failed")
                    2
                }
                val third = Eval.later { events.add("third"); 3 }
                val result = Eval.narrow(lift(first, second, third))

                events shouldBe emptyList<String>()
                shouldThrow<IllegalStateException> { result.value }.message shouldBe "second argument failed"
                events shouldBe listOf("first", "second")
                result.value shouldBe "123"
                result.value shouldBe "123"
                events shouldBe listOf("first", "second", "second", "third")
            }
        }
    }
})
