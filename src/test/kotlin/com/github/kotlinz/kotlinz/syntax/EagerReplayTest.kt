package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.tree.Tree
import com.github.kotlinz.kotlinz.data.tree.tree
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EagerReplayTest : DescribeSpec({
    describe("NonEmptyList.fx") {
        it("should replay 10,000 singleton binds without overflowing the stack") {
            val one = NonEmptyList.pure(1)
            NonEmptyList.fx {
                var total = 0
                repeat(10_000) { total += one.bind() }
                total
            } shouldBe NonEmptyList.pure(10_000)
        }

        it("should finish deeper branches before siblings and preserve duplicates") {
            NonEmptyList.fx {
                val a = nonEmptyListOf(1, 2, 1).bind()
                if (a == 1) nonEmptyListOf(10, 11).bind() else a
            } shouldBe nonEmptyListOf(10, 11, 2, 10, 11)
        }
    }

    describe("Chain.fx") {
        it("should replay 10,000 singleton binds without overflowing the stack") {
            val one = Chain.pure(1)
            Chain.fx {
                var total = 0
                repeat(10_000) { total += one.bind() }
                total
            } shouldBe Chain.pure(10_000)
        }

        it("should drop only empty branches and keep duplicates in order") {
            Chain.fx {
                val a = chainOf(1, 2, 3).bind()
                if (a == 2) Chain.empty<Unit>().bind()
                a + chainOf(10, 20, 10).bind()
            } shouldBe chainOf(11, 21, 11, 13, 23, 13)
        }

        it("should return an empty chain when there are no branches") {
            Chain.fx { Chain.empty<Int>().bind() } shouldBe Chain.empty<Int>()
        }
    }

    describe("Tree.fx") {
        it("should replay 10,000 singleton binds without overflowing the stack") {
            val one = Tree.pure(1)
            Tree.fx {
                var total = 0
                repeat(10_000) { total += one.bind() }
                total
            } shouldBe Tree.pure(10_000)
        }

        it("should graft new children before the original children at every node") {
            Tree.fx {
                val a = tree(1, tree(2, tree(4)), tree(3)).bind()
                a + tree(10, tree(20), tree(30)).bind()
            } shouldBe tree(
                11, tree(21), tree(31),
                tree(12, tree(22), tree(32), tree(14, tree(24), tree(34))),
                tree(13, tree(23), tree(33))
            )
        }
    }
})
