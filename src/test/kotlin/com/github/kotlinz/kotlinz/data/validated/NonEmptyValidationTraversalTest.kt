package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.nonemptymap.NonEmptyMap
import com.github.kotlinz.kotlinz.data.nonemptymap.nonEmptyMapOf
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyValidationTraversalTest : DescribeSpec({
    val lists = ValidatedApplicativeOf(SemigroupOf.from(ListMonoid::class.java))
    val strings = object : ValidatedApplicative<StringMonoid> { override val type = StringMonoid::class.java }
    val list = nonEmptyListOf(3, 1, 2)
    val map = nonEmptyMapOf("c" to 3, "a" to 1, "b" to 2)
    val invalid = { n: Int -> Validated.Invalid<StringMonoid, Int>(StringMonoid("$n")) }

    it("accumulates large list and string errors in input order through both entry points") {
        val values = (0 until 100_000).toList()
        val xs = NonEmptyList(0, values.drop(1))
        val entries = NonEmptyMap.fromMap(values.associateWith { it })!!
        val error = { n: Int -> Validated.Invalid<ListMonoid, Int>(ListMonoid(listOf(n))) }
        val digit = { n: Int -> invalid(n % 10) }
        val expected = StringMonoid("0123456789".repeat(10_000))

        xs.traverse(lists, error) shouldBe Validated.invalid(ListMonoid(values))
        entries.traverse1(lists, error) shouldBe Validated.invalid(ListMonoid(values))
        xs.traverse1(strings, digit) shouldBe Validated.invalid(expected)
        entries.traverse(strings, digit) shouldBe Validated.invalid(expected)
    }

    it("keeps callback order separate from error order for mixed results") {
        val calls = mutableListOf<Int>()
        val validate = { n: Int ->
            calls.add(n)
            if (n == 1) strings.pure(n) else invalid(n)
        }
        list.traverse(strings, validate) shouldBe Validated.invalid(StringMonoid("32"))
        calls shouldBe listOf(2, 1, 3)
        calls.clear()
        map.traverse1(strings, validate) shouldBe Validated.invalid(StringMonoid("32"))
        calls shouldBe listOf(3, 1, 2)
    }

    it("keeps singleton results and successful collection order") {
        nonEmptyListOf(5).traverse1(strings, invalid) shouldBe invalid(5)
        nonEmptyMapOf("x" to 5).traverse(strings, invalid) shouldBe invalid(5)
        list.traverse(strings) { strings.pure(it * 2) } shouldBe Validated.valid(nonEmptyListOf(6, 2, 4))
        val result = Validated.narrow(map.traverse1(strings) { strings.pure(it * 2) })
        val output = NonEmptyMap.narrow((result as Validated.Valid).value)
        output.toMap().toList() shouldBe listOf("c" to 6, "a" to 2, "b" to 4)
    }

    it("snapshots combined lists before later callbacks mutate them") {
        val shared = mutableListOf(1)
        val selective = ValidatedSelectiveOf(SemigroupOf.from(ListMonoid::class.java))
        val result = map.traverse(selective) { n ->
            if (n == 2) shared.clear()
            Validated.Invalid<ListMonoid, Int>(ListMonoid(if (n == 1) shared else listOf(n)))
        }
        result shouldBe Validated.invalid(ListMonoid(listOf(3, 1, 2)))
    }

    it("preserves the original grouping and timing of custom combinations") {
        val calls = mutableListOf<String>()
        val custom = ValidatedApplicativeOf(SemigroupOf<StringMonoid> { a, b ->
            calls.add("${a.value}+${b.value}")
            StringMonoid(b.value + a.value)
        })
        list.traverse1(custom, invalid) shouldBe Validated.invalid(StringMonoid("213"))
        calls shouldBe listOf("1+2", "3+21")
        calls.clear()
        map.traverse(custom, invalid) shouldBe Validated.invalid(StringMonoid("213"))
        calls shouldBe listOf("3+1", "13+2")
    }

    it("respects overridden applicative operations") {
        val custom = object : ValidatedApplicative<StringMonoid> {
            override val type = StringMonoid::class.java
            override fun <A, B> ap(
                f: K1<K1<Validated.T, StringMonoid>, (A) -> B>,
                v: K1<K1<Validated.T, StringMonoid>, A>
            ): Validated<StringMonoid, B> = Validated.invalid(StringMonoid("override"))
        }
        list.traverse(custom, invalid) shouldBe Validated.invalid(StringMonoid("override"))
        map.traverse1(custom, invalid) shouldBe Validated.invalid(StringMonoid("override"))
    }
})
