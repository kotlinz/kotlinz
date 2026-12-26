package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterLiftTest : DescribeSpec({
    describe("Writer lifting") {
        val type = StringMonoid::class.java
        val first = Writer.writer(type, Pair(7, StringMonoid("a")))
        val second = Writer.writer(type, Pair(2, StringMonoid("b")))
        val third = Writer.writer(type, Pair(4, StringMonoid("c")))

        it("should transform the value and preserve the log with liftA and liftM") {
            val label = { n: Int -> "value=$n" }
            val expected = Pair("value=7", StringMonoid("a"))

            Writer.liftA(type, label)(first).run shouldBe expected
            Writer.narrow(Writer.liftM(type, label)(first)).run shouldBe expected
        }

        it("should subtract in argument order and append both logs with liftA2 and liftM2") {
            val subtract = { a: Int, b: Int -> a - b }
            val expected = Pair(5, StringMonoid("ab"))

            Writer.liftA2(type, subtract)(first, second).run shouldBe expected
            Writer.narrow(Writer.liftM2(type, subtract)(first, second)).run shouldBe expected
        }

        it("should combine all three values and logs left to right with liftA3 and liftM3") {
            val record = { a: Int, b: Int, c: Int -> listOf(a, b, c) }
            val expected = Pair(listOf(7, 2, 4), StringMonoid("abc"))

            Writer.liftA3(type, record)(first, second, third).run shouldBe expected
            Writer.narrow(Writer.liftM3(type, record)(first, second, third)).run shouldBe expected
        }
    }
})
