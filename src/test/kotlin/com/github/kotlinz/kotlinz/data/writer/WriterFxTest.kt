package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterFxTest : DescribeSpec({
    val strings = StringMonoid::class.java
    val lists = ListMonoid::class.java

    describe("Writer.fx") {
        it("returns the identity log without binds") {
            Writer.fx(strings) { 42 }.run shouldBe Pair(42, StringMonoid())
            Writer.fx(MonoidOf.from(lists)) { null }.run shouldBe Pair(null, ListMonoid())
        }

        it("appends many string logs in order and keeps the supplied dictionary") {
            val logs = MonoidOf.from(strings)
            val result = Writer.fx(logs) {
                val count = Writer.writer(logs, Pair(20_000, StringMonoid("start"))).bind()
                repeat(count) { Writer.tell(logs, StringMonoid("ab")).bind() }
                Writer.tell(logs, StringMonoid("end")).bind()
                count + 1
            }

            result.run shouldBe Pair(20_001, StringMonoid("start" + "ab".repeat(20_000) + "end"))
            result.logMonoid shouldBe logs
            shouldThrow<IllegalStateException> { result.type }
        }

        it("appends many list logs in order and keeps the log class") {
            val result = Writer.fx(lists) {
                repeat(20_000) { Writer.tell(lists, ListMonoid(listOf(it))).bind() }
                Writer.writer(lists, Pair(21, ListMonoid(listOf(null, "end")))).bind() * 2
            }

            result.run shouldBe Pair(42, ListMonoid((0 until 20_000).toList() + listOf(null, "end")))
            result.type shouldBe lists
        }

        it("honors a custom dictionary even when its values are StringMonoid instances") {
            val reversed = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
            val result = Writer.fx(reversed) {
                Writer.tell(strings, StringMonoid("a")).bind()
                Writer.tell(strings, StringMonoid("b")).bind()
            }

            result.run shouldBe Pair(Unit, StringMonoid("ba"))
            result.logMonoid shouldBe reversed
        }
    }
})
