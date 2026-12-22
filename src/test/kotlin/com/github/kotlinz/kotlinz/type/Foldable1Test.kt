package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyListFoldable1
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class Foldable1Test : DescribeSpec({
    describe("Foldable1 default reductions") {
        val foldable = object : NonEmptyListFoldable1 {
            override fun <A> toList(v: K1<NonEmptyList.T, A>): List<A> = error("Unexpected toList call")
        }

        it("combines elements from the left in encounter order") {
            val calls = mutableListOf<Pair<Int, Int>>()
            foldable.reduceLeft({ a, b ->
                calls.add(a to b)
                a - b
            }, nonEmptyListOf(10, 3, 2)) shouldBe 5
            calls shouldBe listOf(10 to 3, 7 to 2)
        }

        it("combines elements from the right in reverse encounter order") {
            val calls = mutableListOf<Pair<Int, Int>>()
            foldable.reduceRight({ a, b ->
                calls.add(a to b)
                a - b
            }, nonEmptyListOf(10, 3, 2)) shouldBe 9
            calls shouldBe listOf(3 to 2, 10 to 1)
        }

        it("keeps null seeds and intermediate results in both directions") {
            val values = nonEmptyListOf<Int?>(null, 1, null)
            val calls = mutableListOf<Pair<Int?, Int?>>()
            val combine = { a: Int?, b: Int? ->
                calls.add(a to b)
                null
            }
            foldable.reduceLeft(combine, values) shouldBe null
            calls shouldBe listOf(null to 1, null to null)
            calls.clear()
            foldable.reduceRight(combine, values) shouldBe null
            calls shouldBe listOf(1 to null, null to null)
        }

        it("returns a null singleton without invoking the reducer") {
            val singleton = nonEmptyListOf<Int?>(null)
            foldable.reduceLeft({ _, _ -> error("Unexpected reduction") }, singleton) shouldBe null
            foldable.reduceRight({ _, _ -> error("Unexpected reduction") }, singleton) shouldBe null
        }
    }
})
