package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.type.group.Semigroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IorFxAccumulationTest : DescribeSpec({
    describe("Ior.fx warning accumulation") {
        val strings = StringMonoid::class.java
        val lists = ListMonoid::class.java
        val size = 100_000

        it("keeps singleton list warnings in bind order") {
            val results = runBoth(lists) {
                repeat(size) { Ior.both(ListMonoid(listOf(it)), Unit).bind() }
                42
            }
            val expected = Ior.both(ListMonoid(List(size) { it }), 42)
            results.forEach { it shouldBe expected }
        }

        it("keeps single-character warnings in bind order") {
            val results = runBoth(strings) {
                repeat(size) { Ior.both(StringMonoid(if (it % 2 == 0) "a" else "b"), Unit).bind() }
                42
            }
            results.forEach { it shouldBe Ior.both(StringMonoid("ab".repeat(size / 2)), 42) }
        }

        it("appends the terminal list and ignores warnings during cleanup") {
            val results = runBoth(lists) {
                try {
                    repeat(size) { Ior.both(ListMonoid(listOf(it)), Unit).bind() }
                    Ior.left<ListMonoid, Int>(ListMonoid(listOf(size, size + 1))).bind()
                } finally {
                    Ior.both(ListMonoid(listOf(-1)), Unit).bind()
                }
            }
            val expected = Ior.left<ListMonoid, Int>(ListMonoid(List(size + 2) { it }))
            results.forEach { it shouldBe expected }
        }

        it("appends the terminal string after all warnings") {
            val results = runBoth(strings) {
                repeat(size) { Ior.both(StringMonoid("a"), Unit).bind() }
                Ior.left<StringMonoid, Int>(StringMonoid("stop")).bind()
            }
            results.forEach { it shouldBe Ior.left<StringMonoid, Int>(StringMonoid("a".repeat(size) + "stop")) }
        }

        it("returns the original outcome without warnings") {
            runBoth(lists) { 42 }.forEach { it shouldBe Ior.right<ListMonoid, Int>(42) }
            val failure = Ior.left<StringMonoid, Int>(StringMonoid("stop"))
            runBoth(strings) { failure.bind() }.forEach { it shouldBe failure }
        }

        it("right-folds custom dictionaries even for built-in values") {
            val calls = mutableListOf<String>()
            val custom = SemigroupOf<StringMonoid> { a, b ->
                calls.add("${a.value}+${b.value}")
                StringMonoid(a.value + b.value)
            }
            val result = Ior.fx(custom) {
                Ior.both(StringMonoid("a"), Unit).bind()
                Ior.both(StringMonoid("b"), Unit).bind()
                Ior.left<StringMonoid, Int>(StringMonoid("c")).bind()
            }
            result shouldBe Ior.left<StringMonoid, Int>(StringMonoid("abc"))
            calls shouldBe listOf("b+c", "a+bc")
        }
    }
})

private fun <L : Semigroup<*, L>, R> runBoth(
    type: Class<L>,
    block: suspend MonadScope<K1<Ior.T, L>>.() -> R
) = listOf(Ior.fx(type, block), Ior.fx(SemigroupOf.from(type), block))
