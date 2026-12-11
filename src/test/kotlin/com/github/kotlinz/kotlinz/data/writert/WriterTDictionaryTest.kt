package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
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

        it("accumulates typed tell logs in fx and exposes the supplied dictionary") {
            val program = WriterT.fx(identity, logs) {
                WriterT.tell(identity, logs, listOf("start")).bind()
                WriterT.tell(identity, logs, listOf("finish")).bind()
                42
            }

            val (value, log: List<String>) = Identity.narrow(program.run).value
            value shouldBe 42
            log shouldBe listOf("start", "finish")
            program.logMonoid shouldBe logs
            shouldThrow<IllegalStateException> { program.type }
        }

        it("exposes the log class and dictionary when created with a class") {
            val logType = StringMonoid::class.java
            val program = WriterT.fx(identity, logType) {
                WriterT.tell(identity, logType, StringMonoid("start")).bind()
                42
            }

            program.type shouldBe logType
            program.logMonoid.empty shouldBe StringMonoid("")
            Identity.narrow(program.run).value shouldBe Pair(42, StringMonoid("start"))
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
