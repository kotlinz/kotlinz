package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterMappingTest : DescribeSpec({
    describe("Writer") {
        context("mapping") {
            val writer = Writer(StringMonoid::class.java, Pair(1, "log".toStringMonoid()))
            val appendEntry = { value: String -> Writer(ListMonoid::class.java, Pair(value, ListMonoid(listOf("next")))) }

            it("should map both sides and combine logs using the new monoid") {
                val mapped: Writer<ListMonoid, String> = writer.bimap({ ListMonoid(listOf(it.value)) }, Int::toString)
                mapped.type shouldBe ListMonoid::class.java
                (mapped bind appendEntry).run shouldBe Pair("1", ListMonoid(listOf("log", "next")))
            }

            val strings = MonoidOf.from(StringMonoid::class.java)

            it("should map the log once before the value with either bimap overload") {
                val calls = mutableListOf<String>()
                val mapLog = { log: StringMonoid -> log.also { calls.add("log") } }
                val mapValue = { value: Int -> value.also { calls.add("value") } }

                writer.bimap(mapLog, mapValue)
                calls shouldBe listOf("log", "value")
                calls.clear()
                writer.bimap(strings, mapLog, mapValue)
                calls shouldBe listOf("log", "value")
            }

            it("should skip the value mapper when the log mapper throws with either bimap overload") {
                val failure = IllegalStateException("log failed")
                val mapLog: (StringMonoid) -> StringMonoid = { throw failure }
                var valueCalls = 0
                val mapValue = { value: Int -> value.also { valueCalls++ } }

                shouldThrow<IllegalStateException> { writer.bimap(mapLog, mapValue) } shouldBe failure
                shouldThrow<IllegalStateException> { writer.bimap(strings, mapLog, mapValue) } shouldBe failure
                valueCalls shouldBe 0
            }

            it("should sequence mapped logs using the supplied dictionary") {
                val reversed = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
                val mapped = writer.bimap(reversed, { StringMonoid(it.value.uppercase()) }, Int::toString)

                (mapped bind { Writer(strings, Pair(it, StringMonoid("next"))) }).run shouldBe
                        Pair("1", StringMonoid("nextLOG"))
            }

            val logType = Log::class.java
            val taggedWriter = Writer(logType, Pair(1, TaggedLog(3)))
            val appendLog = { value: Int -> Writer(logType, Pair(value * 2, Log(5))) }

            it("should preserve the configured log type through Writer.second") {
                val mapped = taggedWriter second { it + 1 }
                val (value, log) = (mapped bind appendLog).run
                value shouldBe 4
                log.value shouldBe 8
                mapped.type shouldBe logType
            }

            it("should change the log type") {
                val mapped = writer first { s -> ListMonoid(listOf(s.value)) }
                mapped.type shouldBe ListMonoid::class.java
                (mapped bind { a -> Writer(ListMonoid::class.java, Pair(a, ListMonoid(listOf("next")))) }).run shouldBe
                        Pair(1, ListMonoid(listOf("log", "next")))
            }
        }
    }
}) {
    open class Log(val value: Int = 0) : Monoid<Int, Log> {
        override fun mzero(): Log = Log()
        override fun op(a: Log, b: Log): Log = Log(a.value + b.value)
    }

    class TaggedLog(value: Int) : Log(value)
}
