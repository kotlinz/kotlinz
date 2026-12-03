package com.github.kotlinz.kotlinz.data.io

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IOTest : DescribeSpec({
    describe("IO") {
        context("as Monad") {
            val f = { x: Int -> IO.pure(x + 1) }
            val g = { x: Int -> IO.pure(x * 2) }

            it("should satisfy left identity") {
                (IO.pure(1) bind f).unsafeRun() shouldBe f(1).unsafeRun()
            }

            it("should satisfy right identity") {
                (IO.pure(1) bind { IO.pure(it) }).unsafeRun() shouldBe 1
            }

            it("should satisfy associativity") {
                val m = IO.pure(1)
                (m bind f bind g).unsafeRun() shouldBe (m bind { f(it) bind g }).unsafeRun()
            }
        }

        it("should defer the effects of liftA3 and liftM3 and run them left to right") {
            val effects = mutableListOf<String>()
            fun effect(label: String, value: Int) = IO {
                effects += label
                value
            }
            val first = effect("first", 1)
            val second = effect("second", 2)
            val third = effect("third", 3)
            val combine = { a: Int, b: Int, c: Int -> a + b + c }
            val applicative: IO<Int> = IO.liftA3(combine)(first, second, third)
            val monadic = IO.narrow(IO.liftM3(combine)(first, second, third))

            effects shouldBe emptyList()
            applicative.unsafeRun() shouldBe 6
            effects shouldBe listOf("first", "second", "third")

            effects.clear()
            monadic.unsafeRun() shouldBe 6
            effects shouldBe listOf("first", "second", "third")
        }

        context("unsafeRun") {
            it("should defer side effects until run") {
                var count = 0
                val io = IO { count += 1 } fmap { count }
                count shouldBe 0
                io.unsafeRun() shouldBe 1
                io.unsafeRun() shouldBe 2
            }
        }
    }
})
