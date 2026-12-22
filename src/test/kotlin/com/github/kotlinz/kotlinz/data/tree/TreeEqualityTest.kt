package com.github.kotlinz.kotlinz.data.tree

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TreeEqualityTest : DescribeSpec({
    describe("Tree equality and hashing") {
        it("should hash each distinct node once") {
            var calls = 0
            val shared = sharedTree { check(++calls <= 31) }

            shared.hashCode()

            calls shouldBe 31
        }

        it("should compare each distinct pair once across independently built trees") {
            var calls = 0
            val left = sharedTree { check(++calls <= 31) }
            val right = sharedTree {}

            (left == right) shouldBe true
            calls shouldBe 31
        }

        it("should preserve structural equality and the ordered list hash regardless of sharing") {
            fun branch() = tree(2, Tree.leaf(3), Tree.leaf(4))
            val child = branch()
            val shared = tree(1, child, child)
            val expanded = tree(1, branch(), branch())
            val childHash = 31 * 2 + listOf(31 * 3 + 1, 31 * 4 + 1).hashCode()

            (shared == expanded) shouldBe true
            (expanded == shared) shouldBe true
            shared.hashCode() shouldBe expanded.hashCode()
            shared.hashCode() shouldBe 31 + listOf(childHash, childHash).hashCode()
        }

        it("should check both identities and stop at the first unequal child") {
            val unvisited = Tree.leaf(CountingValue(3) { error("Visited a later sibling") })

            fun leaf(n: Int) = Tree.leaf(CountingValue(n))
            val repeated = leaf(1)
            val left = tree(CountingValue(0), repeated, repeated, unvisited)
            val right = tree(CountingValue(0), leaf(1), leaf(2), unvisited.copy())

            (left == right) shouldBe false
            (right == left) shouldBe false
        }

        it("should observe changes to a shared element between hash calls") {
            val value = CountingValue(1)
            val leaf = Tree.leaf(value)
            val shared = tree(CountingValue(0), leaf, leaf)

            shared.hashCode() shouldBe listOf(32, 32).hashCode()
            value.value = 2
            shared.hashCode() shouldBe listOf(63, 63).hashCode()
        }
    }
})

private fun sharedTree(onVisit: () -> Unit): Tree<CountingValue> =
    (1..30).fold(Tree.leaf(CountingValue(0, onVisit))) { child, n ->
        tree(CountingValue(n, onVisit), child, child)
    }

private class CountingValue(var value: Int, private val onVisit: () -> Unit = {}) {
    override fun equals(other: Any?): Boolean {
        onVisit()
        return other is CountingValue && value == other.value
    }

    override fun hashCode(): Int {
        onVisit()
        return value
    }
}
