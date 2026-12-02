package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.law.BifunctorLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterBifunctorTest : DescribeSpec({
    describe("Writer") {
        context("as Bifunctor") {
            val law = BifunctorLaw(object : WriterBifunctor {}) { a, b -> runOf(a) == runOf(b) }
            val writer = Writer(StringMonoid::class.java, Pair(1, "log".toStringMonoid()))
            val f = { s: StringMonoid -> (s.value + "!").toStringMonoid() }
            val g = { s: StringMonoid -> s.value.uppercase().toStringMonoid() }
            val h = { i: Int -> i + 1 }
            val i = { i: Int -> i * 2 }

            it("should satisfy laws") { law.assertSatisfyingBifunctorLaw(writer, f, g, h, i) }

            it("should map both the log and the value") {
                writer.bimap(g, h).run shouldBe Pair(2, "LOG".toStringMonoid())
            }

            val logType = Log::class.java
            val taggedWriter = Writer(logType, Pair(1, TaggedLog(3)))
            val appendLog = { value: Int -> Writer(logType, Pair(value * 2, Log(5))) }

            it("should preserve the configured log type through Writer.second") {
                val mapped = taggedWriter second h
                val (value, log) = (mapped bind appendLog).run
                value shouldBe 4
                log.value shouldBe 8
                mapped.type shouldBe logType
            }

            it("should preserve the configured log type through WriterBifunctor.second") {
                val bifunctor = object : WriterBifunctor {}
                val mapped = Writer.narrow(bifunctor.second(h, taggedWriter))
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

private fun runOf(v: K2<Writer.T, *, *>) = (v as Writer<*, *>).run
