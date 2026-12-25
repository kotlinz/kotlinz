package com.github.kotlinz.kotlinz.data.tree

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class TreeDuplicateTest : DescribeSpec({
    describe("Tree.duplicate") {
        it("should preserve child order and store the original subtree at each node") {
            val leaf = Tree.leaf(4)
            val left = tree(2, leaf)
            val right = Tree.leaf(3)
            val root = tree(1, left, right)

            root.duplicate() shouldBe tree(root, tree(left, Tree.leaf(leaf)), Tree.leaf(right))
        }

        it("should reuse one result per level of a repeatedly shared tree") {
            val root = (1..30).fold(Tree.leaf(0)) { child, _ -> tree(0, child, child) }
            var result = root.duplicate()

            repeat(30) {
                result.children.size shouldBe 2
                (result.children[0] === result.children[1]).shouldBeTrue()
                result = result.children[0]
            }
            result.children.size shouldBe 0
        }

        it("should share results across branches only for identical sources within one call") {
            val leaf = Tree.leaf(3)
            val left = tree(2, leaf)
            val right = tree(2, leaf)
            val root = tree(1, left, right)
            val (first, second) = root.duplicate().children

            (first.root === left).shouldBeTrue()
            (second.root === right).shouldBeTrue()
            (first.children.single() === second.children.single()).shouldBeTrue()
            (first !== root.duplicate().children.first()).shouldBeTrue()
        }
    }
})
