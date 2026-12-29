package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.data.either.Either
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

        it("should defer liftA and liftM and transform a fresh result on each run") {
            var runs = 0
            val next = IO { ++runs }
            val label = { n: Int -> "run $n" }
            val applicative = IO.liftA(label)(next)
            val monadic = IO.narrow(IO.liftM(label)(next))

            runs shouldBe 0
            applicative.unsafeRun() shouldBe "run 1"
            applicative.unsafeRun() shouldBe "run 2"
            monadic.unsafeRun() shouldBe "run 3"
            monadic.unsafeRun() shouldBe "run 4"
        }

        it("should pass results to liftA2 and liftM2 in argument order") {
            val subtract = { a: Int, b: Int -> a - b }
            val first = IO.pure(7)
            val second = IO.pure(2)

            IO.liftA2(subtract)(first, second).unsafeRun() shouldBe 5
            IO.narrow(IO.liftM2(subtract)(first, second)).unsafeRun() shouldBe 5
        }

        it("should skip the second effect when the first fails in liftA2 and liftM2") {
            val failure = IllegalStateException("first failed")
            val first = IO.raiseError<Int>(failure)
            var secondRuns = 0
            val second = IO { ++secondRuns }
            val add = { a: Int, b: Int -> a + b }
            val expected = Either.Left<Throwable, Int>(failure)

            IO.liftA2(add)(first, second).attempt().unsafeRun() shouldBe expected
            IO.narrow(IO.liftM2(add)(first, second)).attempt().unsafeRun() shouldBe expected
            secondRuns shouldBe 0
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
