package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSPrimitivesTest : DescribeSpec({
    describe("RWS primitives") {
        val logs = MonoidOf("") { a, b -> a + b }

        it("matches the type-class instances for a class-backed log") {
            val type = StringMonoid::class.java
            val reader = object : RWSMonadReader<Int, StringMonoid, Int> { override val type = type }
            val writer = object : RWSMonadWriter<Int, StringMonoid, Int> { override val type = type }
            val state = object : RWSMonadState<Int, StringMonoid, Int> { override val type = type }
            val ask = RWS.ask<Int, StringMonoid, Int>(type)
            val entry = StringMonoid("entry")

            ask shouldMatch reader.ask()
            ask.local { it * 2 } shouldMatch reader.local({ it * 2 }, reader.ask())
            RWS.tell<Int, StringMonoid, Int>(type, entry) shouldMatch writer.tell(entry)
            RWS.get<Int, StringMonoid, Int>(type) shouldMatch state.get()
            RWS.put<Int, StringMonoid, Int>(type, 7) shouldMatch state.put(7)
            RWS.modify<Int, StringMonoid, Int>(type) { it + 1 } shouldMatch state.modify { it + 1 }
        }

        it("matches the type-class instances for a dictionary-backed log") {
            val reader = object : RWSMonadReaderWithMonoid<Int, String, Int> { override val logMonoid = logs }
            val writer = object : RWSMonadWriterWithMonoid<Int, String, Int> { override val logMonoid = logs }
            val state = object : RWSMonadStateWithMonoid<Int, String, Int> { override val logMonoid = logs }
            val ask = RWS.ask<Int, String, Int>(logs)

            ask shouldMatch reader.ask()
            ask.local { it * 2 } shouldMatch reader.local({ it * 2 }, reader.ask())
            RWS.tell<Int, String, Int>(logs, "entry") shouldMatch writer.tell("entry")
            RWS.get<Int, String, Int>(logs) shouldMatch state.get()
            RWS.put<Int, String, Int>(logs, 7) shouldMatch state.put(7)
            RWS.modify<Int, String, Int>(logs) { it + 1 } shouldMatch state.modify { it + 1 }
        }

        it("defers local and modify callbacks and invokes each once per run") {
            val calls = mutableListOf<Int>()
            val program = RWS.modify<Int, String, Int>(logs) { state ->
                calls.add(state)
                state + 1
            }.local { environment ->
                calls.add(environment)
                environment * 2
            }

            calls shouldBe emptyList<Int>()
            program.run(2, 10) shouldBe Triple(Unit, 11, "")
            calls shouldBe listOf(2, 10)
            program.run(3, 20) shouldBe Triple(Unit, 21, "")
            calls shouldBe listOf(2, 10, 3, 20)
        }
    }
})

private infix fun <W, A> RWS<Int, W, Int, A>.shouldMatch(other: RWS<Int, W, Int, A>) {
    run(2, 10) shouldBe other.run(2, 10)
}
