package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListKFoldMapTest : DescribeSpec({
    describe("foldMap with concatenation monoids") {
        val strings = MonoidOf.from(StringMonoid::class.java)
        val lists = MonoidOf.from(ListMonoid::class.java)

        it("returns the identities without mapping empty inputs") {
            val empty = listKOf<Int>()
            empty.foldMap(StringMonoid::class.java) { error("Unexpected mapping") } shouldBe StringMonoid()
            empty.foldMap(ListMonoid::class.java) { error("Unexpected mapping") } shouldBe ListMonoid()
            empty.foldMap(strings) { error("Unexpected mapping") } shouldBe StringMonoid()
            empty.foldMap(lists) { error("Unexpected mapping") } shouldBe ListMonoid()
        }

        it("appends each mapped chunk before mapping the next element") {
            val values = listKOf(3, 1, 2)
            val visited = mutableListOf<Int>()
            val chunk = mutableListOf<Int?>()
            values.foldMap(lists) {
                visited.add(it)
                chunk.clear()
                chunk.addAll(listOf(it, null))
                ListMonoid(chunk)
            } shouldBe ListMonoid(listOf(3, null, 1, null, 2, null))
            visited shouldBe listOf(3, 1, 2)
            values.foldMap(strings) { StringMonoid("[$it]") } shouldBe StringMonoid("[3][1][2]")
            listKOf(4).foldMap(lists) { ListMonoid(listOf(it)) } shouldBe ListMonoid(listOf(4))
            listKOf(4).foldMap(strings) { StringMonoid("$it") } shouldBe StringMonoid("4")
        }

        it("concatenates 100,000 singleton chunks through both overloads") {
            val values = List(100_000) { it }
            val input = ListK(values)
            val expected = StringMonoid("0123456789".repeat(10_000))
            val digit = { i: Int -> StringMonoid((i % 10).toString()) }
            val singleton = { i: Int -> ListMonoid(listOf(i)) }

            input.foldMap(StringMonoid::class.java, digit) shouldBe expected
            input.foldMap(strings, digit) shouldBe expected
            input.foldMap(ListMonoid::class.java, singleton) shouldBe ListMonoid(values)
            input.foldMap(lists, singleton) shouldBe ListMonoid(values)
        }

        it("interleaves mapping and combining for custom dictionaries with built-in values") {
            val events = mutableListOf<String>()
            val reverse = MonoidOf(StringMonoid()) { left, right ->
                events.add("combine ${left.value}+${right.value}")
                StringMonoid(right.value + left.value)
            }

            listKOf(1, 2, 3).foldMap(reverse) {
                events.add("map $it")
                StringMonoid("$it")
            } shouldBe StringMonoid("321")
            events shouldBe listOf("map 1", "combine +1", "map 2", "combine 1+2", "map 3", "combine 21+3")
        }
    }
})
