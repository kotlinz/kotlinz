package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.ChainFoldable
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.compose.Compose
import com.github.kotlinz.kotlinz.data.coproduct.Coproduct
import com.github.kotlinz.kotlinz.data.product.Product
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class CompositeFoldableLengthTest : DescribeSpec({
    val large = (1..30).fold(Chain.one(1)) { xs, _ -> xs + xs }
    val outer = object : ChainFoldable {}

    describe("ProductFoldable.length") {
        it("queries each component length once") {
            val first = LengthProbe()
            val second = LengthProbe()
            val product = Product(large, Chain.one(2))

            Product.foldable(first, second).length(product) shouldBe large.size + 1
            first.lengths shouldBe listOf(large.size)
            second.lengths shouldBe listOf(1)
        }

        it("throws when the sum exceeds Int.MAX_VALUE") {
            shouldThrow<ArithmeticException> {
                Product.foldable(LengthProbe(), LengthProbe()).length(Product(large, large))
            }
        }
    }

    describe("ComposeFoldable.length") {
        it("queries each inner length once in outer fold order") {
            val inner = LengthProbe()
            val composed = Compose<Chain.T, Chain.T, Int>(chainOf(large, Chain.empty(), Chain.one(2)))

            Compose.foldable(outer, inner).length(composed) shouldBe large.size + 1
            inner.lengths shouldBe listOf(large.size, 0, 1)
        }

        it("throws when the accumulated length exceeds Int.MAX_VALUE") {
            val composed = Compose<Chain.T, Chain.T, Int>(chainOf(large, large))
            shouldThrow<ArithmeticException> {
                Compose.foldable(outer, LengthProbe()).length(composed)
            }
        }
    }

    describe("CoproductFoldable.length") {
        it("queries only the selected branch") {
            val left = LengthProbe()
            val right = LengthProbe()
            val foldable = Coproduct.foldable(left, right)

            foldable.length(Coproduct.left<Chain.T, Chain.T, Int>(large)) shouldBe large.size
            left.lengths shouldBe listOf(large.size)
            right.lengths shouldBe emptyList<Int>()

            foldable.length(Coproduct.right<Chain.T, Chain.T, Int>(Chain.one(2))) shouldBe 1
            left.lengths shouldBe listOf(large.size)
            right.lengths shouldBe listOf(1)
        }
    }
})

private class LengthProbe : ChainFoldable {
    val lengths = mutableListOf<Int>()

    override fun <A> length(v: K1<Chain.T, A>): Int = super.length(v).also { lengths.add(it) }

    override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<Chain.T, A>): B =
        error("Unexpected component traversal")

    override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<Chain.T, A>): B =
        error("Unexpected component traversal")
}
