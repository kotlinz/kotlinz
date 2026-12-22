package com.github.kotlinz.kotlinz.data.function

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class Function1ComposeTest : DescribeSpec({
    describe("Function1 composition") {
        val increment = Function1<Int, Int> { it + 1 }
        val steps = 1..100_000

        it("runs a left-associated andThen pipeline without overflowing the stack") {
            val pipeline = steps.fold(Function1.id<Int>()) { acc, _ -> acc andThen increment }

            pipeline.run(0) shouldBe 100_000
            pipeline(1) shouldBe 100_001
        }

        it("runs a right-associated pipeline without overflowing the stack") {
            val pipeline = steps.fold(Function1.id<Int>()) { acc, _ -> acc compose increment }

            pipeline.run(0) shouldBe 100_000
            pipeline(1) shouldBe 100_001
        }

        it("supports deep composition through the category instance") {
            val category = object : Function1Category {}
            val pipeline = steps.fold(category.id<Int>()) { acc, _ -> category.compose(increment, acc) }

            pipeline.run(0) shouldBe 100_000
            pipeline(1) shouldBe 100_001
        }

        it("passes intermediate values between composed branches in order") {
            val format = Function1<Int, String> { "item-$it" }
            val length = Function1<String, Int> { it.length }
            val even = Function1<Int, Boolean> { it % 2 == 0 }
            val pipeline = (even compose length) compose (increment andThen format)

            pipeline(9) shouldBe false
            pipeline(8) shouldBe true
        }

        it("propagates the original exception and skips later stages") {
            val failure = IllegalArgumentException("invalid input")
            val format = Function1<Int, String> { it.toString() }
            val parse = Function1<String, Long> { throw failure }
            var called = false
            val later = Function1<Long, Unit> { called = true }
            val pipeline = format andThen parse andThen later

            runCatching { pipeline(1) }.exceptionOrNull() shouldBe failure
            called shouldBe false
        }
    }
})
