package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyListReduceMapTest : DescribeSpec({
    describe("reduceMap with concatenation semigroups") {
        val strings = SemigroupOf.from(StringMonoid::class.java)
        val lists = SemigroupOf.from(ListMonoid::class.java)

        it("returns the mapped singleton unchanged through both overloads") {
            val input = nonEmptyListOf(1)
            val string = StringMonoid("one")
            val list = ListMonoid(listOf(1, null))

            (input.reduceMap(StringMonoid::class.java) { string } === string) shouldBe true
            (input.reduceMap(strings) { string } === string) shouldBe true
            (input.reduceMap(ListMonoid::class.java) { list } === list) shouldBe true
            (input.reduceMap(lists) { list } === list) shouldBe true
        }

        it("concatenates 100,000 singleton chunks in order through both overloads") {
            val input = NonEmptyList(0, (1 until 100_000).toList())
            val expectedString = StringMonoid("0123456789".repeat(10_000))
            val expectedList = ListMonoid(List(100_000) { it })
            val digit = { i: Int -> StringMonoid((i % 10).toString()) }
            val singleton = { i: Int -> ListMonoid(listOf(i)) }

            input.reduceMap(StringMonoid::class.java, digit) shouldBe expectedString
            input.reduceMap(strings, digit) shouldBe expectedString
            input.reduceMap(ListMonoid::class.java, singleton) shouldBe expectedList
            input.reduceMap(lists, singleton) shouldBe expectedList
        }

        it("finishes mapping before reading shared list chunks") {
            val chunk = mutableListOf<Int>()
            nonEmptyListOf(3, 1, 2).reduceMap(lists) {
                chunk.add(it)
                ListMonoid(chunk)
            } shouldBe ListMonoid(listOf(3, 1, 2, 3, 1, 2, 3, 1, 2))
        }

        it("maps before combining left to right for a custom dictionary of built-in values") {
            val events = mutableListOf<String>()
            val reverse = SemigroupOf<StringMonoid> { left, right ->
                events.add("combine ${left.value}+${right.value}")
                StringMonoid(right.value + left.value)
            }

            nonEmptyListOf(1, 2, 3).reduceMap(reverse) {
                events.add("map $it")
                StringMonoid("$it")
            } shouldBe StringMonoid("321")
            events shouldBe listOf("map 1", "map 2", "map 3", "combine 1+2", "combine 21+3")
        }
    }
})
