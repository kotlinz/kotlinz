package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.type.applicative.Apply
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TreeTraversalTest : DescribeSpec({
    describe("Tree traversal") {
        val input = tree(0, tree(1, Tree.leaf(2)), Tree.leaf(3))
        val expected = Tuple2(StringMonoid("0123"), tree("0", tree("1", Tree.leaf("2")), Tree.leaf("3")))
        val applicative = Tuple2.monad(StringMonoid::class.java)
        val apply = object : Apply<K1<Tuple2.T, StringMonoid>> by applicative {}

        it("should visit each node once in pre-order and preserve effect order and shape with traverse") {
            val visited = mutableListOf<Int>()
            val result = input.traverse(applicative) { value ->
                visited.add(value)
                Tuple2(StringMonoid(value.toString()), value.toString())
            }

            visited shouldBe listOf(0, 1, 2, 3)
            result shouldBe expected
        }

        it("should visit each node once in pre-order and preserve effect order and shape with Apply alone") {
            val visited = mutableListOf<Int>()
            val result = input.traverse1(apply) { value ->
                visited.add(value)
                Tuple2(StringMonoid(value.toString()), value.toString())
            }

            visited shouldBe listOf(0, 1, 2, 3)
            result shouldBe expected
        }
    }
})
