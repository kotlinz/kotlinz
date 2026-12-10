package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterDictionaryTest : DescribeSpec({
    val logs = MonoidOf<List<String>>(emptyList()) { left, right -> left + right }

    describe("Writer with a log dictionary") {
        it("combines typed logs in sequencing order") {
            val start = Writer(logs, Pair(1, listOf("start")))
            val result = start bind { value -> Writer.writer(logs, Pair(value + 1, listOf("finish"))) }
            val (value, log) = result.run
            val typedLog: List<String> = log

            value shouldBe 2
            typedLog shouldBe listOf("start", "finish")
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
