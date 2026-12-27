package com.github.kotlinz.kotlinz.data.nonemptylist

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyListLiftTest : DescribeSpec({
    describe("NonEmptyList lifting") {
        it("should preserve order and duplicates with liftA and liftM") {
            val values = nonEmptyListOf(2, 1, 2)
            val label = { n: Int -> "item$n" }
            val expected = nonEmptyListOf("item2", "item1", "item2")

            NonEmptyList.liftA(label)(values) shouldBe expected
            NonEmptyList.liftM(label)(values) shouldBe expected
        }

        it("should combine each left value with every right value using liftA2 and liftM2") {
            val left = nonEmptyListOf(10, 20)
            val right = nonEmptyListOf(1, 2, 3)
            val subtract = { a: Int, b: Int -> a - b }
            val expected = nonEmptyListOf(9, 8, 7, 19, 18, 17)

            NonEmptyList.liftA2(subtract)(left, right) shouldBe expected
            NonEmptyList.liftM2(subtract)(left, right) shouldBe expected
        }

        it("should enumerate all combinations with the last input varying fastest using liftA3 and liftM3") {
            val first = nonEmptyListOf("a", "b")
            val second = nonEmptyListOf(1, 2)
            val third = nonEmptyListOf('x', 'y')
            val combine = { a: String, b: Int, c: Char -> "$a$b$c" }
            val expected = nonEmptyListOf("a1x", "a1y", "a2x", "a2y", "b1x", "b1y", "b2x", "b2y")

            NonEmptyList.liftA3(combine)(first, second, third) shouldBe expected
            NonEmptyList.liftM3(combine)(first, second, third) shouldBe expected
        }
    }
})
