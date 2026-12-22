package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.monad.MonadWriter
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterDictionaryTest : DescribeSpec({
    val logs = MonoidOf<List<String>>(emptyList()) { left, right -> left + right }

    describe("Writer with a log dictionary") {
        val logType = StringMonoid::class.java
        val ordinary = MonoidOf.from(logType)
        val reversed = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
        val classFunctor = object : WriterFunctor<StringMonoid> {
            override val type = logType
        }

        it("preserves the source dictionary through both functor instances") {
            val source = Writer.writer(reversed, Pair(1, StringMonoid("a")))
            val next = { value: Int -> Writer.writer(ordinary, Pair(value, StringMonoid("b"))) }

            listOf(classFunctor, Writer.instance(ordinary)).forEach { functor ->
                val mapped = Writer.narrow(functor.fmap({ it }, source))

                (mapped bind next).run shouldBe Pair(1, StringMonoid("ba"))
                mapped.logMonoid shouldBe reversed
                shouldThrow<IllegalStateException> { mapped.type }
            }
        }

        it("keeps the source log class when mapping through a dictionary") {
            val source = Writer.writer(logType, Pair(1, StringMonoid("a")))
            val mapped = Writer.narrow(Writer.instance(reversed).fmap(Int::toString, source))

            mapped.type shouldBe logType
            mapped.logMonoid shouldBe source.logMonoid
        }

        it("passes a list log dictionary to generic MonadWriter code") {
            fun <F> logSteps(writer: MonadWriter<F, List<String>>): K1<F, Unit> =
                writer.bind({ writer.tell(listOf("finish")) }, writer.tell(listOf("start")))

            val result = Writer.narrow(logSteps(Writer.instance(logs)))
            result.run shouldBe Pair(Unit, listOf("start", "finish"))
        }

        it("combines typed logs in sequencing order") {
            val start = Writer(logs, Pair(1, listOf("start")))
            val result = start bind { value -> Writer.writer(logs, Pair(value + 1, listOf("finish"))) }
            val (value, log) = result.run
            val typedLog: List<String> = log

            value shouldBe 2
            typedLog shouldBe listOf("start", "finish")
        }

        it("accumulates typed tell logs in fx and exposes the supplied dictionary") {
            val program = Writer.fx(logs) {
                Writer.tell(logs, listOf("start")).bind()
                Writer.tell(logs, listOf("finish")).bind()
                42
            }

            val (value, log: List<String>) = program.run
            value shouldBe 42
            log shouldBe listOf("start", "finish")
            program.logMonoid shouldBe logs
            shouldThrow<IllegalStateException> { program.type }
        }

        it("exposes the log class and dictionary when created with a class") {
            val program = Writer.fx(logType) {
                Writer.tell(logType, StringMonoid("start")).bind()
                42
            }

            program.type shouldBe logType
            program.logMonoid.empty shouldBe StringMonoid("")
            program.run shouldBe Pair(42, StringMonoid("start"))
        }

        it("uses the dictionary identity for pure") {
            val pure = Writer.pure(logs, 1)
            val next = Writer.writer(logs, Pair(2, listOf("next")))

            pure.run shouldBe Pair(1, emptyList<String>())
            (pure bind { next }).run shouldBe next.run
        }

        it("combines the function log before the argument log") {
            val function = Writer.writer(logs, Pair({ n: Int -> n + 1 }, listOf("function")))
            val argument = Writer.writer(logs, Pair(1, listOf("argument")))

            (argument ap function).run shouldBe Pair(2, listOf("function", "argument"))
        }
    }
})
