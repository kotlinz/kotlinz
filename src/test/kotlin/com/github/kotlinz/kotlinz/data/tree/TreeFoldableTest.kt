package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TreeFoldableTest : DescribeSpec({
    describe("TreeFoldable") {
        val foldable = object : TreeFoldable {}
        // A strict fold would overflow the stack even if it stopped calling the mapper.
        val deep = (1..20_000).fold(Tree.leaf(0)) { child, n -> tree(n, child) }

        it("should return a nullable root without traversing the children") {
            val child = Tree.leaf<Int?>(1)
            foldable.firstOrNone(tree(null, child)) shouldBe Maybe.Just(null)
            foldable.firstOrNone(tree(1, deep, deep)) shouldBe Maybe.Just(1)
        }

        it("should stop at a Just(null) root match") {
            foldable.firstMap(tree(1, deep, deep)) {
                it shouldBe 1
                Maybe.Just<String?>(null)
            } shouldBe Maybe.Just(null)
        }

        it("should stop at the first descendant match in pre-order") {
            val visited = mutableListOf<Int>()
            val t = tree(1, tree(2, Tree.leaf(4), deep), Tree.leaf(3), deep)
            foldable.firstMap(t) {
                visited.add(it)
                if (it > 2) Maybe.Just(it.toString()) else Maybe.None()
            } shouldBe Maybe.Just("4")
            visited shouldBe listOf(1, 2, 4)
        }

        it("should visit each occurrence of a shared subtree when no node matches") {
            val visited = mutableListOf<Int>()
            val shared = tree(2, Tree.leaf(3))
            foldable.firstMap(tree(1, shared, shared)) {
                visited.add(it)
                Maybe.None<Int>()
            } shouldBe Maybe.None<Int>()
            visited shouldBe listOf(1, 2, 3, 2, 3)
        }
    }
})
