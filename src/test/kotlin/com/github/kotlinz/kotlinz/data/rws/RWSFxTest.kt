package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSFxTest : DescribeSpec({
    describe("RWS.fx log accumulation") {
        val strings = StringMonoid::class.java
        val lists = ListMonoid::class.java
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

        it("returns the identity and initial state for empty blocks") {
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
