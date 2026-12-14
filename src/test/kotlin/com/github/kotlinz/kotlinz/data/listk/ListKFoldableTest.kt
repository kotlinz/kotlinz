package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.concurrent.atomic.AtomicInteger

class ListKFoldableTest : DescribeSpec({
    describe("ListK") {
        context("as Foldable") {
            val foldable = object : ListKFoldable {}
            val law = FoldableLaw(foldable)
            val firstFocus = object : ListKFoldable {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListK.T, A>): B =
                    error("First-focus lookup should not fold")
            }

            it("should satisfy laws with non-empty list") { law.assertSatisfyingFoldableLaw(listKOf(1, 2, 3)) }
            it("should satisfy laws with empty list") { law.assertSatisfyingFoldableLaw(listKOf<Int>()) }

            it("should read the head without folding and preserve a null head") {
                firstFocus.firstOrNone(listKOf(1, 2)) shouldBe Maybe.Just(1)
                firstFocus.firstOrNone(listKOf(null, 2)) shouldBe Maybe.Just<Int?>(null)
                firstFocus.firstOrNone(listKOf<Int>()) shouldBe Maybe.None<Int>()
            }

            it("should map in order through the first match, including a null result") {
                val visited = mutableListOf<Int>()
                val result = firstFocus.firstMap<Int, Int?>(listKOf(1, 2, 3)) { value ->
                    visited.add(value)
                    when (value) {
                        1 -> Maybe.None()
                        2 -> Maybe.Just<Int?>(null)
                        else -> Maybe.Just(value)
                    }
                }

                result shouldBe Maybe.Just<Int?>(null)
                visited shouldBe listOf(1, 2)
            }

            it("should return None when the list is empty or no element matches") {
                foldable.firstMap<Int, Int>(listKOf()) { error("Empty list has no elements to map") } shouldBe Maybe.None<Int>()
                foldable.firstMap(listKOf(1, 2)) { Maybe.None<Int>() } shouldBe Maybe.None<Int>()
            }

            it("should fold from the left") {
                listKOf(1, 2, 3).foldl(10) { acc, a -> acc - a } shouldBe 4
            }

            it("should fold from the right") {
                listKOf(1, 2, 3).foldr(10) { a, acc -> a - acc } shouldBe -8
            }

            it("should foldMap in order") {
                listKOf(1, 2, 3).foldMap(StringMonoid::class.java) { it.toString().toStringMonoid() } shouldBe "123".toStringMonoid()
            }

            it("should construct one foldMap receiver per call for any input length") {
                listOf(0, 1, 5).forEach { size ->
                    val before = CountingStringMonoid.receiverConstructions.get()
                    val values = List(size) { it.toString() }

                    val result = listKOf(*values.toTypedArray()).foldMap(CountingStringMonoid::class.java) {
                        CountingStringMonoid(it)
                    }

                    result.value shouldBe values.joinToString("")
                    CountingStringMonoid.receiverConstructions.get() - before shouldBe 1
                }
            }

            it("should provide length and isEmpty") {
                foldable.length(listKOf(1, 2, 3)) shouldBe 3
                foldable.isEmpty(listKOf<Int>()) shouldBe true
            }
        }
    }
})

internal class CountingStringMonoid(val value: String) : Monoid<String, CountingStringMonoid> {
    constructor() : this("") {
        receiverConstructions.incrementAndGet()
    }

    override fun mzero(): CountingStringMonoid = CountingStringMonoid("")

    override fun op(a: CountingStringMonoid, b: CountingStringMonoid): CountingStringMonoid =
        CountingStringMonoid(a.value + b.value)

    companion object {
        val receiverConstructions = AtomicInteger()
    }
}
