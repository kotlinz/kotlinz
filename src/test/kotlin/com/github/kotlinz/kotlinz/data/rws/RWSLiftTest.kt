package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSLiftTest : DescribeSpec({
    describe("RWS lifting with a monoid class") {
        val type = StringMonoid::class.java
        val add = RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(s, s + r, StringMonoid("a")) }
        val multiply = RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(s, s * r, StringMonoid("b")) }
        val subtract = RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(s, s - r, StringMonoid("c")) }

        it("should transform the value and preserve the state transition and log with liftA and liftM") {
            val label = { n: Int -> "value=$n" }
            val liftA = RWS.liftA<Int, StringMonoid, Int, Int, String>(type, label)
            val liftM = RWS.liftM<Int, StringMonoid, Int, Int, String>(type, label)
            val expected = Triple("value=3", 5, StringMonoid("a"))

            liftA(add).run(2, 3) shouldBe expected
            RWS.narrow(liftM(add)).run(2, 3) shouldBe expected
        }

        it("should thread state and append logs left to right with liftA2 and liftM2") {
            val difference = { a: Int, b: Int -> a - b }
            val liftA2 = RWS.liftA2<Int, StringMonoid, Int, Int, Int, Int>(type, difference)
            val liftM2 = RWS.liftM2<Int, StringMonoid, Int, Int, Int, Int>(type, difference)
            val expected = Triple(-2, 10, StringMonoid("ab"))

            liftA2(add, multiply).run(2, 3) shouldBe expected
            RWS.narrow(liftM2(add, multiply)).run(2, 3) shouldBe expected
        }

        it("should share the environment and preserve argument and log order with liftA3 and liftM3") {
            val record = { a: Int, b: Int, c: Int -> listOf(a, b, c) }
            val liftA3 = RWS.liftA3<Int, StringMonoid, Int, Int, Int, Int, List<Int>>(type, record)
            val liftM3 = RWS.liftM3<Int, StringMonoid, Int, Int, Int, Int, List<Int>>(type, record)
            val expected = Triple(listOf(3, 5, 10), 8, StringMonoid("abc"))

            liftA3(add, multiply, subtract).run(2, 3) shouldBe expected
            RWS.narrow(liftM3(add, multiply, subtract)).run(2, 3) shouldBe expected
        }
    }
})
