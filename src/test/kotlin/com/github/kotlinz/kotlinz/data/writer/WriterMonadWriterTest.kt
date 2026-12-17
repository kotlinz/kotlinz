package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.law.MonadWriterLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterMonadWriterTest : DescribeSpec({
    describe("Writer") {
        val type = StringMonoid::class.java
        val monad = object : WriterMonadWriter<StringMonoid> { override val type = type }

        context("as MonadWriter") {
            val law = MonadWriterLaw(monad, StringMonoid(""), { a, b -> StringMonoid(a.value + b.value) }) { (it as Writer<*, *>).run }
            it("should satisfy laws") { law.assertSatisfyingMonadWriterLaw(1, StringMonoid("a"), StringMonoid("b")) }
        }

        it("preserves the log class and order across concrete and MonadWriter operations") {
            val log = StringMonoid("ab")
            val wrap = { w: StringMonoid -> StringMonoid("left-" + w.value + "-right") }
            val writer = monad.writer(Pair(1, log))
            val dictionary = Writer.instance(writer.logMonoid)
            val input = writer fmap { Pair(it, wrap) }

            val listened = listOf(writer.listen(), monad.listen(writer))
            val transformed = listOf(writer.censor(wrap), monad.pass(input), Writer.narrow(monad.censor(wrap, writer)))
            val dictionaryListen = Writer.narrow(dictionary.listen(writer))
            val dictionaryPass = Writer.narrow(dictionary.pass(input))
            val dictionaryCensor = Writer.narrow(dictionary.censor(wrap, writer))

            writer.type shouldBe type
            (listened + transformed).forEach { it.type shouldBe type }
            (listened + dictionaryListen).forEach { it.run shouldBe Pair(Pair(1, log), log) }
            (transformed + dictionaryPass + dictionaryCensor).forEach { it.run shouldBe Pair(1, StringMonoid("left-ab-right")) }
        }

        context("with primitives") {
            it("should accumulate output with tell") {
                val program = Writer.tell(type, StringMonoid("a")) bind { Writer.tell(type, StringMonoid("b")) }
                program.run shouldBe Pair(Unit, StringMonoid("ab"))
            }

            it("should expose output with listen") {
                Writer.writer(type, Pair(1, StringMonoid("log"))).listen().run shouldBe Pair(Pair(1, StringMonoid("log")), StringMonoid("log"))
            }

            it("should modify output with censor") {
                Writer.writer(type, Pair(1, StringMonoid("log"))).censor { StringMonoid(it.value.uppercase()) }.run shouldBe Pair(1, StringMonoid("LOG"))
            }

            it("should project output with listens") {
                val listened = Writer.narrow(monad.listens({ it.value.length }, Writer.tell(type, StringMonoid("abc"))))
                listened.run shouldBe Pair(Pair(Unit, 3), StringMonoid("abc"))
            }
        }
    }
})
