package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.nonemptymap.NonEmptyMap
import com.github.kotlinz.kotlinz.data.nonemptymap.NonEmptyMapFoldable
import com.github.kotlinz.kotlinz.data.nonemptymap.nonEmptyMapOf
import com.github.kotlinz.kotlinz.data.nonemptyset.NonEmptySet
import com.github.kotlinz.kotlinz.data.nonemptyset.NonEmptySetFoldable
import com.github.kotlinz.kotlinz.data.nonemptyset.nonEmptySetOf
import com.github.kotlinz.kotlinz.data.zipper.ListZipper
import com.github.kotlinz.kotlinz.data.zipper.ListZipperFoldable
import com.github.kotlinz.kotlinz.optics.Fold
import com.github.kotlinz.kotlinz.optics.andThen
import com.github.kotlinz.kotlinz.optics.fromFoldable
import com.github.kotlinz.kotlinz.optics.preview
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class FoldableFirstTest : DescribeSpec({
    describe("First-focus queries without a full fold") {
        it("searches map values in key insertion order after a replacement") {
            val foldable = object : NonEmptyMapFoldable<String> {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<K1<NonEmptyMap.T, String>, A>): B =
                    error("Unexpected foldl")
            }
            val map = nonEmptyMapOf("z" to null, "b" to 2, "a" to 3, "c" to 1, "d" to 5, "b" to 7)
            checkQueries(foldable, map)
        }

        it("searches distinct set elements in insertion order") {
            val foldable = object : NonEmptySetFoldable {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<NonEmptySet.T, A>): B =
                    error("Unexpected foldl")
            }
            checkQueries(foldable, nonEmptySetOf(null, 7, 3, 7, 1, 5))
        }

        it("searches edited zipper elements in list order at every focus position") {
            val foldable = object : ListZipperFoldable {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListZipper.T, A>): B =
                    error("Unexpected foldl")
            }
            val zipper = ListZipper.of<Int?>(0, 7, 2, 4, 5).set(null).moveTo(3).set(1).moveTo(2).set(3)
            checkQueries(foldable, zipper)
            (0 until zipper.size).forEach { checkQueries(foldable, zipper.moveTo(it)) }
        }
    }
})

private fun <F> checkQueries(foldable: Foldable<F>, values: K1<F, Int?>) {
    val fold = Fold.fromFoldable<F, Int?>(foldable)
    foldable.firstOrNone(values) shouldBe Maybe.Just<Int?>(null)
    fold.preview(values) shouldBe Maybe.Just<Int?>(null)

    val visits = mutableListOf<Int?>()
    foldable.firstMap(values) {
        visits.add(it)
        if (it == 7) Maybe.Just<String?>(null) else Maybe.None()
    } shouldBe Maybe.Just<String?>(null)
    visits shouldBe listOf(null, 7)

    visits.clear()
    val ones = Fold<Int?, Int> {
        visits.add(it)
        if (it == 1) listOf(1) else emptyList()
    }
    (fold andThen ones).preview(values) shouldBe Maybe.Just(1)
    visits shouldBe listOf(null, 7, 3, 1)

    visits.clear()
    foldable.firstMap(values) {
        visits.add(it)
        Maybe.None<Int>()
    } shouldBe Maybe.None<Int>()
    visits shouldBe listOf(null, 7, 3, 1, 5)
}
