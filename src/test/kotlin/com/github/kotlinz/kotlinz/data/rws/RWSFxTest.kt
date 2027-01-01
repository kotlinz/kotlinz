package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe

class RWSFxTest : DescribeSpec({
    describe("RWS.fx log accumulation") {
        val strings = StringMonoid::class.java
        val lists = ListMonoid::class.java
        val sets = SetMonoid::class.java as Class<SetMonoid<Int>>
        val multisets = MultisetMonoid::class.java as Class<MultisetMonoid<Int>>
        val size = 100_000

        it("preserves singleton string writes in order on each run") {
            val write = RWS<Int, StringMonoid, Int, Unit>(strings) { r, s ->
                Triple(Unit, s + 1, StringMonoid(if ((r + s) % 2 == 0) "a" else "b"))
            }
            programs(strings) { repeat(size) { write.bind() } }.forEach { program ->
                program.run(0, 0) shouldBe Triple(Unit, size, StringMonoid("ab".repeat(size / 2)))
                program.run(1, 2) shouldBe Triple(Unit, size + 2, StringMonoid("ba".repeat(size / 2)))
            }
        }

        it("preserves singleton list writes in order on each run") {
            val write = RWS<Int, ListMonoid, Int, Unit>(lists) { r, s ->
                Triple(Unit, s + r, ListMonoid(listOf(s)))
            }
            programs(lists) { repeat(size) { write.bind() } }.forEach { program ->
                val first = program.run(1, 0)
                program.run(2, 1) shouldBe Triple(Unit, 2 * size + 1, ListMonoid(List(size) { 2 * it + 1 }))
                first shouldBe Triple(Unit, size, ListMonoid(List(size) { it }))
            }
        }

        it("preserves first encounter order and repeated counts independently on each run") {
            val setWrite = RWS<Int, SetMonoid<Int>, Int, Unit>(sets) { r, s ->
                Triple(Unit, s + 1, SetMonoid(setOf(r, s)))
            }
            val multisetWrite = RWS<Int, MultisetMonoid<Int>, Int, Unit>(multisets) { r, s ->
                Triple(Unit, s + 1, MultisetMonoid(mapOf(r to 2, s to 1)))
            }
            programs(sets) { repeat(2) { setWrite.bind() } }.forEach { program ->
                val first = program.run(3, 0)
                program.run(4, 1).third.value.toList() shouldBe listOf(4, 1, 2)
                first.third.value.toList() shouldBe listOf(3, 0, 1)
            }
            programs(multisets) { repeat(2) { multisetWrite.bind() } }.forEach { program ->
                val first = program.run(3, 0)
                program.run(4, 1).third.counts.toList() shouldBe listOf(4 to 4, 1 to 1, 2 to 1)
                first.third.counts.toList() shouldBe listOf(3 to 4, 0 to 1, 1 to 1)
            }
        }

        it("hashes distinct singleton keys a linear number of times across both overloads") {
            val keys = List(256) { CountingKey(it) }
            val setType = SetMonoid::class.java as Class<SetMonoid<CountingKey>>
            val multisetType = MultisetMonoid::class.java as Class<MultisetMonoid<CountingKey>>
            programs(setType) {
                keys.forEach { RWS.tell<Int, SetMonoid<CountingKey>, Int>(setType, SetMonoid(setOf(it))).bind() }
            }.forEach { it.run(0, 0).third.value.size shouldBe keys.size }
            programs(multisetType) {
                keys.forEach { RWS.tell<Int, MultisetMonoid<CountingKey>, Int>(multisetType, MultisetMonoid(mapOf(it to 1))).bind() }
            }.forEach { it.run(0, 0).third.counts.size shouldBe keys.size }

            keys.sumOf { it.hashes } shouldBeLessThan 40 * keys.size
        }

        it("rejects overflowing counts at the offending bind") {
            programs(multisets) {
                RWS.tell<Int, MultisetMonoid<Int>, Int>(multisets, MultisetMonoid(mapOf(1 to Int.MAX_VALUE))).bind()
                RWS.tell<Int, MultisetMonoid<Int>, Int>(multisets, MultisetMonoid(mapOf(1 to 1))).bind()
                error("Unexpected continuation")
            }.forEach { program -> shouldThrow<ArithmeticException> { program.run(0, 0) } }
        }

        it("discards the entire bind when the block catches a multiset overflow") {
            val initial = MultisetMonoid(mapOf(1 to 2, 2 to Int.MAX_VALUE))
            val overflow = MultisetMonoid(mapOf(1 to 1, 3 to 1, 2 to 1))
            programs(multisets) {
                RWS.tell<Int, MultisetMonoid<Int>, Int>(multisets, initial).bind()
                try {
                    RWS.tell<Int, MultisetMonoid<Int>, Int>(multisets, overflow).bind()
                    error("Expected overflow")
                } catch (_: ArithmeticException) {
                    RWS.tell<Int, MultisetMonoid<Int>, Int>(multisets, MultisetMonoid(mapOf(4 to 1))).bind()
                }
            }.forEach { program ->
                program.run(0, 0).third.counts.toList() shouldBe listOf(1 to 2, 2 to Int.MAX_VALUE, 4 to 1)
            }
        }

        it("returns the identity and initial state for empty blocks") {
            programs(sets) {}.forEach { it.run(1, 2) shouldBe Triple(Unit, 2, SetMonoid<Int>()) }
            programs(multisets) {}.forEach { it.run(1, 2) shouldBe Triple(Unit, 2, MultisetMonoid<Int>()) }
            programs(strings) {}.forEach { it.run(1, 2) shouldBe Triple(Unit, 2, StringMonoid()) }
            programs(lists) {}.forEach { it.run(1, 2) shouldBe Triple(Unit, 2, ListMonoid()) }
        }

        it("combines custom dictionary logs immediately at each bind") {
            val calls = mutableListOf<String>()
            val reverse = MonoidOf(StringMonoid()) { a, b ->
                calls.add(b.value)
                StringMonoid(b.value + a.value)
            }
            val program = RWS.fx<Int, StringMonoid, Int, Unit>(reverse) {
                RWS.tell<Int, StringMonoid, Int>(strings, StringMonoid("a")).bind()
                calls shouldBe listOf("a")
                RWS.tell<Int, StringMonoid, Int>(strings, StringMonoid("b")).bind()
            }

            program.run(1, 2) shouldBe Triple(Unit, 2, StringMonoid("ba"))
            calls shouldBe listOf("a", "b")
        }
    }
})

private fun <W : Monoid<*, W>> programs(
    type: Class<W>,
    block: suspend MonadScope<K3<RWS.T, Int, W, Int>>.() -> Unit
) = listOf(RWS.fx(type, block), RWS.fx(MonoidOf.from(type), block))

private class CountingKey(private val id: Int) {
    var hashes = 0

    override fun hashCode(): Int {
        hashes++
        return id
    }
}
