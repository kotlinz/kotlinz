package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterTDictionaryTest : DescribeSpec({
    val identity = object : IdentityMonad {}
    val logs = MonoidOf<List<String>>(emptyList()) { left, right -> left + right }

    describe("WriterT with a log dictionary") {
        it("combines typed logs in sequencing order over Identity") {
            val start = WriterT(identity, logs, Identity(Pair(1, listOf("start"))))
            val result = start bind { value -> WriterT.writer(identity, logs, Pair(value + 1, listOf("finish"))) }
            val (value, log) = Identity.narrow(result.run).value
            val typedLog: List<String> = log

            value shouldBe 2
            typedLog shouldBe listOf("start", "finish")
        }

        it("uses the dictionary identity for pure and lift") {
            val pure = WriterT.pure(identity, logs, 1)
            val lifted = WriterT.lift(identity, logs, Identity(2))
            val next = WriterT.writer(identity, logs, Pair(2, listOf("next")))

            pure.run shouldBe Identity(Pair(1, emptyList<String>()))
            lifted.run shouldBe Identity(Pair(2, emptyList<String>()))
            (pure bind { next }).run shouldBe next.run
        }

        it("combines the function log before the argument log") {
            val function = WriterT.writer(identity, logs, Pair({ n: Int -> n + 1 }, listOf("function")))
            val argument = WriterT.writer(identity, logs, Pair(1, listOf("argument")))

            (argument ap function).run shouldBe Identity(Pair(2, listOf("function", "argument")))
        }
    }
})
