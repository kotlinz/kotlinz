package com.github.kotlinz.kotlinz.data.function

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class Function0LiftTest : DescribeSpec({
    describe("Function0 lifting") {
        it("should defer liftA and liftM and recompute the argument on every invocation") {
            var calls = 0
            val next = Function0 { ++calls }
            val double = { x: Int -> x * 2 }
            val applicative = Function0.liftA(double)(next)
            val monadic = Function0.narrow(Function0.liftM(double)(next))

            calls shouldBe 0
            applicative() shouldBe 2
            applicative() shouldBe 4
            monadic() shouldBe 6
            monadic() shouldBe 8
        }

        it("should run both arguments of liftA2 and liftM2 in order and preserve their positions") {
            var calls = 0
            val first = Function0 { "first${++calls}" }
            val second = Function0 { "second${++calls}" }
            val pair = { a: String, b: String -> a to b }
            val applicative = Function0.liftA2(pair)(first, second)
            val monadic = Function0.narrow(Function0.liftM2(pair)(first, second))

            calls shouldBe 0
            applicative() shouldBe ("first1" to "second2")
            monadic() shouldBe ("first3" to "second4")
        }

        it("should run liftA3 and liftM3 arguments left to right before combining them") {
            val events = mutableListOf<String>()
            fun argument(name: String) = Function0 { events.add(name); name }
            val combine = { a: String, b: String, c: String ->
                events.add("combine")
                "$a$b$c"
            }
            val applicative = Function0.liftA3(combine)(argument("a"), argument("b"), argument("c"))
            val monadic = Function0.narrow(Function0.liftM3(combine)(argument("a"), argument("b"), argument("c")))

            events shouldBe emptyList<String>()
            listOf(applicative, monadic).forEach { computation ->
                computation() shouldBe "abc"
                events shouldBe listOf("a", "b", "c", "combine")
                events.clear()
            }
        }

        it("should propagate an argument failure without running later arguments or the lifted function") {
            val failure = IllegalStateException("second argument failed")
            val first = Function0.pure(1)
            val second = Function0<Int> { throw failure }
            val third = Function0<Int> { error("unexpected third argument") }
            val combine = { _: Int, _: Int, _: Int -> error("unexpected combination") }
            val applicative = Function0.liftA3(combine)(first, second, third)
            val monadic = Function0.narrow(Function0.liftM3(combine)(first, second, third))

            shouldThrow<IllegalStateException> { applicative() } shouldBe failure
            shouldThrow<IllegalStateException> { monadic() } shouldBe failure
        }
    }
})
