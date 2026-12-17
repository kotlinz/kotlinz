package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterTMonadWriterTest : DescribeSpec({
    val io = object : IOMonad {}
    val type = StringMonoid::class.java
    val instance = object : WriterTMonadWriter<IO.T, StringMonoid> {
        override val monad = io
        override val type = type
    }
    val log = StringMonoid("ab")

    it("preserves the log class when writing over IO") {
        val writer = instance.writer(Pair(1, log))
        writer.type shouldBe type
        IO.narrow(writer.run).unsafeRun() shouldBe Pair(1, log)
    }

    it("runs IO once per run across concrete and MonadWriter log operations") {
        var runs = 0
        val writer = WriterT(io, type, IO {
            runs += 1
            Pair(1, log)
        })
        val dictionary = WriterT.instance(io, writer.logMonoid)
        val wrap = { w: StringMonoid -> StringMonoid("left-" + w.value + "-right") }
        val input = writer fmap { Pair(it, wrap) }

        fun <A> checkRuns(result: WriterT<IO.T, StringMonoid, A>, expected: Pair<A, StringMonoid>) {
            repeat(2) {
                val before = runs
                IO.narrow(result.run).unsafeRun() shouldBe expected
                runs shouldBe before + 1
            }
        }

        val listened = listOf(writer.listen(), instance.listen(writer))
        val transformed = listOf(writer.censor(wrap), instance.pass(input), WriterT.narrow(instance.censor(wrap, writer)))
        val dictionaryListen = WriterT.narrow(dictionary.listen(writer))
        val dictionaryPass = WriterT.narrow(dictionary.pass(input))
        val dictionaryCensor = WriterT.narrow(dictionary.censor(wrap, writer))

        runs shouldBe 0
        (listened + transformed).forEach { it.type shouldBe type }
        (listened + dictionaryListen).forEach { checkRuns(it, Pair(Pair(1, log), log)) }
        (transformed + dictionaryPass + dictionaryCensor).forEach { checkRuns(it, Pair(1, StringMonoid("left-ab-right"))) }
    }
})
