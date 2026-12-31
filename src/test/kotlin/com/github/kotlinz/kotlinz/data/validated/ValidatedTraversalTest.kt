package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.applicative.Applicative
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ValidatedTraversalTest : DescribeSpec({
    describe("ListK and Chain validation") {
        val lists = object : ValidatedApplicative<ListMonoid> { override val type = ListMonoid::class.java }
        val strings = object : ValidatedApplicative<StringMonoid> { override val type = StringMonoid::class.java }
        val input = listOf(1, 2, 3, 4)

        it("recognizes inherited defaults for batched accumulation") {
            lists.reductionClass shouldBe ListMonoid::class.java
            strings.reductionClass shouldBe StringMonoid::class.java
        }

        it("collects 100,000 singleton list errors in order") {
            val values = (0 until 100_000).toList()
            listOf(lists, ValidatedApplicativeOf(SemigroupOf.from(lists.type))).forEach { app ->
                assertErrors(values, app, ListMonoid(values)) { Validated.invalid(ListMonoid(listOf(it))) }
            }
        }

        it("collects 100,000 single-character errors in order") {
            val values = (0 until 100_000).toList()
            listOf(strings, ValidatedApplicativeOf(SemigroupOf.from(strings.type))).forEach { app ->
                assertErrors(values, app, StringMonoid("0123456789".repeat(10_000))) {
                    Validated.invalid(StringMonoid((it % 10).toString()))
                }
            }
        }

        it("evaluates right to left while preserving order within and between errors") {
            val visited = mutableListOf<Int>()
            assertErrors(input, lists, ListMonoid(listOf(1, -1, 3, -3))) {
                visited.add(it)
                if (it % 2 == 0) Validated.valid(it) else Validated.invalid(ListMonoid(listOf(it, -it)))
            }
            visited shouldBe input.reversed() + input.reversed()
        }

        it("keeps a single failure even when its error is empty") {
            assertErrors(input, strings, StringMonoid("")) {
                if (it == 2) Validated.invalid(StringMonoid("")) else Validated.valid(it)
            }
        }

        it("preserves successful values in input order") {
            val app = ValidatedApplicativeOf(SemigroupOf.from(strings.type))
            val expected = input.map { it * 2 }
            ListK(input).traverse(app) { Validated.valid(it * 2) } shouldBe Validated.valid(ListK(expected))
            Chain.fromList(input).traverse(app) { Validated.valid(it * 2) } shouldBe Validated.valid(Chain.fromList(expected))
        }

        it("honors an overridden ap even for a built-in error type") {
            val app = object : ValidatedApplicative<StringMonoid> {
                override val type = StringMonoid::class.java

                override fun <A, B> ap(
                    f: K1<K1<Validated.T, StringMonoid>, (A) -> B>,
                    v: K1<K1<Validated.T, StringMonoid>, A>
                ): Validated<StringMonoid, B> = applyValidated(f, v) { a, b -> StringMonoid(b.value + a.value) }
            }
            assertErrors(input, app, StringMonoid("4321")) { Validated.invalid(StringMonoid(it.toString())) }
        }

        it("uses the custom dictionary on each pair of failures in right-fold order") {
            val calls = mutableListOf<Pair<String, String>>()
            val app = ValidatedApplicativeOf(SemigroupOf<StringMonoid> { a, b ->
                calls.add(a.value to b.value)
                StringMonoid(b.value + a.value)
            })
            assertErrors(input, app, StringMonoid("431")) {
                if (it == 2) Validated.valid(it) else Validated.invalid(StringMonoid(it.toString()))
            }
            val expected = listOf("3" to "4", "1" to "43")
            calls shouldBe expected + expected
        }
    }
})

private fun <E> assertErrors(
    values: List<Int>,
    app: Applicative<K1<Validated.T, E>>,
    expected: E,
    validate: (Int) -> Validated<E, Int>
) {
    ListK(values).traverse(app, validate) shouldBe Validated.invalid(expected)
    Chain.fromList(values).traverse(app, validate) shouldBe Validated.invalid(expected)
}
