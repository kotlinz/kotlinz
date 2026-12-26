package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

class ChainSegmentsTest : DescribeSpec({
    describe("Chain segment reuse") {
        it("should share every level when joining a doubled outer chain") {
            val outer = doubled<K1<Chain.T, Int>>(Chain.one(1))

            Chain.join(outer).checkDoubling(1)
        }

        it("should preserve order and skip empty chains across shared segments") {
            val segment = chainOf<K1<Chain.T, Int>>(chainOf(1, 2), Chain.empty(), Chain.one(3))
            val outer = segment.append(Chain.one(4)) + segment

            Chain.join(outer).toList() shouldBe listOf(1, 2, 3, 4, 1, 2, 3)
        }

        it("should reuse joined segments from wrapped lists and linked list remainders") {
            val values = listOf<K1<Chain.T, Int>>(Chain.one(1), chainOf(2, 3))
            val linked = LinkedList(listOf(Chain.one(0)) + values).toChain()
            val (_, rest) = (linked.uncons() as Maybe.Just).value

            listOf(values.toChain(), rest).forEach { segment ->
                val joined = Chain.join(segment + segment)
                val concat = joined.node as ChainNode.Concat
                (concat.left === concat.right) shouldBe true
                joined.toList() shouldBe listOf(1, 2, 3, 1, 2, 3)
            }
        }

        it("should reject overflow when joining shared segments") {
            val inner = doubled(1)

            shouldThrow<ArithmeticException> { Chain.join(Chain.one<K1<Chain.T, Int>>(inner).append(inner)) }
        }

        it("should join deeply nested concatenations without recursion on the JVM stack") {
            val deep = (1..50_000).fold(Chain.empty<K1<Chain.T, Int>>()) { chain, i -> chain.append(Chain.one(i)) }

            Chain.join(deep).last() shouldBe 50_000
        }

        it("should share every level of a doubled chain paired with itself or an independent chain") {
            val left = doubled(1)
            val right = doubled("a")

            (left zip left).checkDoubling(1 to 1)
            (left align left).checkDoubling(Ior.both(1, 1))
            (left zip right).checkDoubling(1 to "a")
            (left align right).checkDoubling(Ior.both(1, "a"))
        }

        it("should distinguish partners and preserve order across different boundaries") {
            val segment = chainOf(1, 2)
            val left = segment + segment
            val right = (Chain.one("a") + Chain.one("b")) + chainOf("c", "d")
            val pairs = listOf(1 to "a", 2 to "b", 1 to "c", 2 to "d")

            (left zip right).toList() shouldBe pairs
            (left align right).toList() shouldBe pairs.map { (a, b) -> Ior.both(a, b) }
        }

        it("should truncate zip and retain either unmatched suffix after a shared prefix") {
            val left = doubled(1)
            val right = doubled(2)
            val both = doubled(Ior.both(1, 2))

            (left.append(3) zip right).checkDoubling(1 to 2)
            (left zip right.append(4)).checkDoubling(1 to 2)
            ((left.append(3) align right) == both.append(Ior.left(3))) shouldBe true
            ((left align right.append(4)) == both.append(Ior.right(4))) shouldBe true
        }

        it("should reuse repeated segments in an unmatched suffix") {
            val empty = Chain.empty<Int>()
            val values = doubled(1)

            (values align empty).checkDoubling(Ior.left(1))
            (empty align values).checkDoubling(Ior.right(1))
        }

        it("should pair deeply nested concatenations without recursion on the JVM stack") {
            val deep = (1..50_000).fold(Chain.empty<Int>()) { chain, i -> chain.append(i) }

            (deep zip deep).last() shouldBe (50_000 to 50_000)
            (deep align deep).last() shouldBe Ior.both(50_000, 50_000)
        }

        it("should invoke callbacks at every logical position of repeated segments") {
            val segment = chainOf(1, 2)
            val values = segment + segment
            var bound = 0
            var zipped = 0
            var aligned = 0
            val instance = object : ChainSemialign {}

            (values bind { Chain.one(++bound) }) shouldBe chainOf(1, 2, 3, 4)
            values.zipWith(values) { _, _ -> ++zipped } shouldBe chainOf(1, 2, 3, 4)
            instance.alignWith({ ++aligned }, values, values) shouldBe chainOf(1, 2, 3, 4)
        }
    }
})

private fun <A> doubled(value: A): Chain<A> =
    (1..30).fold(Chain.one(value)) { chain, _ -> chain + chain }

private fun <A> Chain<A>.checkDoubling(expected: A) {
    size shouldBe (1 shl 30)
    var current = node
    repeat(30) {
        val concat = current as ChainNode.Concat
        (concat.left === concat.right) shouldBe true
        current = concat.left
    }
    first() shouldBe expected
}
