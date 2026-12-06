package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKFoldable
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.zipper.ListZipper
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class FoldableGuideTest : DescribeSpec({
    describe("Foldable guide") {
        it("can call the documented members directly on concrete values") {
            nonEmptyListOf(1, 2).toList() shouldBe listOf(1, 2)
            ListZipper.of(1, 2).toList() shouldBe listOf(1, 2)
            chainOf(1, 2).toList() shouldBe listOf(1, 2)
            chainOf<Int>().isEmpty() shouldBe true
            lazyListOf(1, 2).toList() shouldBe listOf(1, 2)
            lazyListOf<Int>().isEmpty() shouldBe true
        }

        it("can call the generic operations through a Foldable instance") {
            val foldable: Foldable<ListK.T> = object : ListKFoldable {}
            val numbers = listKOf(1, 2, 3, 4)

            foldable.toList(numbers) shouldBe listOf(1, 2, 3, 4)
            foldable.length(numbers) shouldBe 4
            foldable.isEmpty(listKOf<Int>()) shouldBe true
        }

        it("collects elements in left-fold order with the default toList") {
            val foldable = object : Foldable<ListK.T> {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListK.T, A>): B =
                    ListK.narrow(v).value.fold(initial, f)

                override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<ListK.T, A>): B =
                    error("Expected toList to use foldl")
            }

            foldable.toList(listKOf(3, 1, 3, 2)) shouldBe listOf(3, 1, 3, 2)
            foldable.toList(listKOf<Int>()) shouldBe emptyList<Int>()
        }
    }
})
