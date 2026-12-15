package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class FoldableSizeTest : DescribeSpec({
    describe("Foldable size defaults") {
        it("counts up to Int.MAX_VALUE and rejects the next element") {
            val foldable = SeededCountFoldable(Int.MAX_VALUE - 1)
            foldable.length(listKOf(1)) shouldBe Int.MAX_VALUE
            shouldThrow<ArithmeticException> { foldable.length(listKOf(1, 2)) }
        }

        it("detects a nonempty structure even when an unchecked count would wrap to zero") {
            val foldable = SeededCountFoldable(-1)
            foldable.isEmpty(listKOf<Int>()) shouldBe true
            foldable.isEmpty(listKOf(1)) shouldBe false
        }
    }
})

private class SeededCountFoldable(private val count: Int) : Foldable<ListK.T> {
    override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<ListK.T, A>): B {
        // Simulate a large prefix of the length fold without iterating over it.
        @Suppress("UNCHECKED_CAST")
        val start = if (initial is Int) count as B else initial
        return ListK.narrow(v).value.fold(start, f)
    }

    override fun <A, B> foldr(initial: B, f: (A, B) -> B, v: K1<ListK.T, A>): B =
        ListK.narrow(v).value.foldRight(initial, f)
}
