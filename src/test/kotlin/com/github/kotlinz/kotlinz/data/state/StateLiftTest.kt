package com.github.kotlinz.kotlinz.data.state

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class StateLiftTest : DescribeSpec({
    describe("State lifting") {
        val increment = State.state<Int, Int> { n -> Pair(n, n + 1) }
        val double = State.state<Int, Int> { n -> Pair(n, n * 2) }
        val decrement = State.state<Int, Int> { n -> Pair(n, n - 1) }

        it("should transform the value and preserve the transition with liftA and liftM") {
            val label = { n: Int -> "value=$n" }
            val expected = Pair("value=3", 4)
            val liftA = State.liftA<Int, Int, String>(label)
            val liftM = State.liftM<Int, Int, String>(label)

            liftA(increment).run(3) shouldBe expected
            State.narrow(liftM(increment)).run(3) shouldBe expected
        }

        it("should pass the first transition's state to the second with liftA2 and liftM2") {
            val difference = { a: Int, b: Int -> a - b }
            val expected = Pair(-1, 8)
            val liftA2 = State.liftA2<Int, Int, Int, Int>(difference)
            val liftM2 = State.liftM2<Int, Int, Int, Int>(difference)

            liftA2(increment, double).run(3) shouldBe expected
            State.narrow(liftM2(increment, double)).run(3) shouldBe expected
        }

        it("should thread state left to right through all three arguments with liftA3 and liftM3") {
            val record = { a: Int, b: Int, c: Int -> listOf(a, b, c) }
            val expected = Pair(listOf(3, 4, 8), 7)
            val liftA3 = State.liftA3<Int, Int, Int, Int, List<Int>>(record)
            val liftM3 = State.liftM3<Int, Int, Int, Int, List<Int>>(record)

            liftA3(increment, double, decrement).run(3) shouldBe expected
            State.narrow(liftM3(increment, double, decrement)).run(3) shouldBe expected
        }
    }
})
