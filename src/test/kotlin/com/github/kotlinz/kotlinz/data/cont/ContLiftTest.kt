package com.github.kotlinz.kotlinz.data.cont

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ContLiftTest : DescribeSpec({
    describe("Cont lifting") {
        val first = Cont<String, Int> { k -> "first(${k(7)})" }
        val second = Cont<String, Int> { k -> "second(${k(2)})" }

        it("should transform each value passed to the continuation with liftA and liftM") {
            val twice = Cont<String, Int> { k -> "${k(1)}, ${k(3)}" }
            val double = { n: Int -> n * 2 }
            val applicative = Cont.liftA<String, Int, Int>(double)(twice)
            val monadic = Cont.narrow(Cont.liftM<String, Int, Int>(double)(twice))

            applicative.run { "value=$it" } shouldBe "value=2, value=6"
            monadic.run { "value=$it" } shouldBe "value=2, value=6"
        }

        it("should nest the second computation inside the first with liftA2 and liftM2") {
            val subtract = { a: Int, b: Int -> a - b }
            val liftA2 = Cont.liftA2<String, Int, Int, Int>(subtract)
            val liftM2 = Cont.liftM2<String, Int, Int, Int>(subtract)

            liftA2(first, second).run { "result=$it" } shouldBe "first(second(result=5))"
            Cont.narrow(liftM2(first, second)).run { "result=$it" } shouldBe "first(second(result=5))"
        }

        val digits = { a: Int, b: Int, c: Int -> "$a$b$c" }
        val liftA3 = Cont.liftA3<String, Int, Int, Int, String>(digits)
        val liftM3 = Cont.liftM3<String, Int, Int, Int, String>(digits)

        it("should run all three computations in argument order with liftA3 and liftM3") {
            val third = Cont<String, Int> { k -> "third(${k(4)})" }

            liftA3(first, second, third).eval() shouldBe "first(second(third(724)))"
            Cont.narrow(liftM3(first, second, third)).eval() shouldBe "first(second(third(724)))"
        }

        it("should skip the remaining computation and final continuation when the second exits early") {
            val stop = Cont<String, Int> { "stopped" }
            val third = Cont<String, Int> { error("Unexpected third computation") }
            val finish = { _: String -> error("Unexpected final continuation") }

            liftA3(first, stop, third).run(finish) shouldBe "first(stopped)"
            Cont.narrow(liftM3(first, stop, third)).run(finish) shouldBe "first(stopped)"
        }
    }
})
