package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.data.ior.Ior
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TreeSharingTest : DescribeSpec({
    describe("Tree.bind and Tree.extend") {
        it("should invoke callbacks once per occurrence in pre-order") {
            val branch = tree(1, Tree.leaf(2))
            val input = tree(0, branch, branch)
            var bindCalls = 0
            var extendCalls = 0

            input.bind { Tree.leaf(++bindCalls) }.flatten() shouldBe (1..5).toList()
            bindCalls shouldBe 5
            input.extend { ++extendCalls }.flatten() shouldBe (1..5).toList()
            extendCalls shouldBe 5
        }
    }

    describe("Tree.zip and Tree.align") {
        it("should construct one result node per level for repeated pairs") {
            var input = Tree.leaf(0)
            (1..30).forEach { depth ->
                input = tree(0, input, input)
                (input zip input).sharedDepth() shouldBe depth
                (input align input).sharedDepth() shouldBe depth
            }
        }

        it("should reuse a pair only when both source identities match") {
            val x = Tree.leaf(1)
            val y = Tree.leaf("a")
            val left = tree(0, x, x.copy(), x, x)
            val right = tree("b", y, y, y.copy(), y)

            listOf(left zip right, left align right).forEach { result ->
                val (first, second, third, fourth) = result.children
                (first === second) shouldBe false
                (first === third) shouldBe false
                (first === fourth) shouldBe true
            }
        }

        it("should reuse unmatched descendants across branches separately for each side") {
            val leaf = Tree.leaf(3)
            val branch = tree(2, leaf, leaf, leaf.copy())
            val left = tree(0, tree(1, branch, leaf), Tree.leaf(1))
            val right = tree(0, Tree.leaf(1), tree(1, branch, leaf))

            (left zip right).flatten() shouldBe listOf(0 to 0, 1 to 1, 1 to 1)
            val (l, r) = (left align right).children
            l.children[0].root shouldBe Ior.left<Int, Int>(2)
            r.children[0].root shouldBe Ior.right<Int, Int>(2)
            listOf(l, r).forEach { side ->
                val (parent, shared) = side.children
                (parent.children[0] === shared) shouldBe true
                (parent.children[1] === shared) shouldBe true
                (parent.children[2] === shared) shouldBe false
            }
        }

        it("should invoke callbacks once per occurrence in pre-order") {
            val leaf = Tree.leaf(1)
            val left = tree(0, leaf, leaf, tree(2, leaf, leaf))
            val right = tree(0, leaf, leaf)
            var zipCalls = 0
            var alignCalls = 0

            left.zipWith(right) { _, _ -> ++zipCalls }.flatten() shouldBe (1..3).toList()
            zipCalls shouldBe 3
            val aligned = object : TreeSemialign {}.alignWith({ ++alignCalls }, left, right)
            aligned.flatten() shouldBe (1..6).toList()
            alignCalls shouldBe 6
        }
    }
})

private fun Tree<*>.sharedDepth(): Int {
    if (children.isEmpty()) return 0
    children.size shouldBe 2
    (children[0] === children[1]) shouldBe true
    return 1 + children[0].sharedDepth()
}
