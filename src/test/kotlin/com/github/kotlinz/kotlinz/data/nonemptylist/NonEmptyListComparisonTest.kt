package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.type.eq.Eq
import com.github.kotlinz.kotlinz.type.eq.eq
import com.github.kotlinz.kotlinz.type.order.Order
import com.github.kotlinz.kotlinz.type.order.order
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

class NonEmptyListComparisonTest : DescribeSpec({
    describe("NonEmptyList comparisons") {
        it("should compare different heads once without reading the tails") {
            val tail = object : AbstractList<Int>() {
                override val size = 3
                override fun get(index: Int): Int = error("Unexpected tail read at index $index")
            }
            val left = NonEmptyList(0, tail)
            val right = NonEmptyList(1, tail)
            val elementEq = Int.eq
            val elementOrder = Int.order
            var equalityCalls = 0
            var orderCalls = 0

            val eq = NonEmptyList.eq(Eq.by<Int> { a, b ->
                equalityCalls++
                elementEq.eqv(a, b)
            })
            val order = NonEmptyList.order(Order.by<Int> { a, b ->
                orderCalls++
                elementOrder.compare(a, b)
            })

            eq.eqv(left, right) shouldBe false
            equalityCalls shouldBe 1
            order.lt(left, right) shouldBe true
            orderCalls shouldBe 1
        }

        it("should reject unequal sizes before comparing elements for equality") {
            val eq = NonEmptyList.eq(Eq.by<Int> { _, _ -> error("Unexpected element comparison") })

            eq.eqv(nonEmptyListOf(1), nonEmptyListOf(1, 2)) shouldBe false
        }

        it("should compare equal heads using sequential tails") {
            val eq = NonEmptyList.eq(Int.eq)
            val order = NonEmptyList.order(Int.order)
            val left = NonEmptyList(1, LinkedList(listOf(2, 3)))
            val equal = NonEmptyList(1, LinkedList(listOf(2, 3)))
            val greater = NonEmptyList(1, LinkedList(listOf(2, 4)))
            val prefix = NonEmptyList(1, LinkedList(listOf(2)))

            eq.eqv(left, equal) shouldBe true
            eq.eqv(left, greater) shouldBe false
            eq.eqv(left, prefix) shouldBe false
            order.compare(left, equal) shouldBe 0
            order.lt(left, greater) shouldBe true
            order.lt(prefix, left) shouldBe true
            order.gt(left, prefix) shouldBe true
            order.lt(greater, NonEmptyList(1, LinkedList(listOf(3)))) shouldBe true
        }
    }
})
