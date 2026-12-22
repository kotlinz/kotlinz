package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IOInterpreterTest : DescribeSpec({
    describe("unsafeRun") {
        val depth = 100_000

        it("should evaluate deep map chains") {
            val io = (1..depth).fold(IO.pure(0)) { acc, _ -> acc fmap { it + 1 } }
            io.unsafeRun() shouldBe depth
        }

        it("should evaluate deep bind chains") {
            val io = (1..depth).fold(IO.pure(0)) { acc, _ -> acc bind { IO.pure(it + 1) } }
            io.unsafeRun() shouldBe depth
        }

        it("should evaluate deep mixed chains") {
            val increment = IO.pure { n: Int -> n + 1 }
            val io = (1..depth).fold(IO.pure(0)) { acc, index ->
                when (index % 4) {
                    0 -> acc fmap { it + 1 }
                    1 -> acc bind { IO.pure(it + 1) }
                    2 -> acc ap increment
                    else -> IO.join(IO.pure<K1<IO.T, Int>>(acc)) fmap { it + 1 }
                }
            }
            io.unsafeRun() shouldBe depth
        }

        it("should unwind deep handlers when recovery callbacks throw") {
            val original = IllegalStateException()
            val replacement = AssertionError()
            var calls = 0
            val io = (1..depth).fold(IO.raiseError<Int>(original)) { acc, _ ->
                acc handleErrorWith {
                    calls++
                    throw replacement
                }
            }
            val recovered = io handleError { if (it === replacement) 42 else -1 }

            recovered.unsafeRun() shouldBe 42
            calls shouldBe depth
        }

        it("should skip failed continuations and retire handlers before subsequent effects") {
            val failure = IllegalArgumentException()
            var mapped = false
            val io = IO.raiseError<Int>(failure)
                .fmap { mapped = true; it }
                .handleError { 1 }
                .handleError { -1 }
                .bind { IO.raiseError<Int>(failure) }
                .handleError { if (it === failure) 2 else -1 }

            io.unsafeRun() shouldBe 2
            mapped shouldBe false
        }

        it("should run the function before the argument afresh on every application") {
            val events = mutableListOf<String>()
            val function = IO {
                events += "function"
                { n: Int -> n + 1 }
            }
            val argument = IO {
                events += "argument"
                events.size
            }
            val io = argument ap function

            events shouldBe emptyList()
            io.unsafeRun() shouldBe 3
            io.unsafeRun() shouldBe 5
            events shouldBe listOf("function", "argument", "function", "argument")
        }
    }
})
