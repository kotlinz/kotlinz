package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterTSequencingTest : DescribeSpec({
    val io = object : IOMonad {}
    val logType = StringMonoid::class.java
    val reversed = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
    val instance = object : WriterTMonad<IO.T, StringMonoid> {
        override val monad = io
        override val type = logType
    }

    fun programs(events: MutableList<String>, fail: Boolean = false): List<WriterT<IO.T, StringMonoid, Int>> {
        val function = WriterT(io, reversed, IO {
            events.add("function")
            if (fail) error("function failed")
            Pair({ n: Int -> n + 1 }, StringMonoid("f"))
        })
        val argument = WriterT(io, reversed, IO {
            events.add("argument")
            Pair(1, StringMonoid("a"))
        })
        return listOf(instance.ap(function, argument), instance.bind({ g -> instance.fmap(g, argument) }, function))
    }

    describe("WriterT application and equivalent monadic sequencing") {
        it("runs each effect once in order per run and uses the instance's log class") {
            val events = mutableListOf<String>()
            programs(events).forEach { result ->
                result.type shouldBe logType
                result.logMonoid.combine(StringMonoid("x"), StringMonoid("y")) shouldBe StringMonoid("xy")
                repeat(2) {
                    events shouldBe emptyList<String>()
                    IO.narrow(result.run).unsafeRun() shouldBe Pair(2, StringMonoid("fa"))
                    events shouldBe listOf("function", "argument")
                    events.clear()
                }
            }
        }

        it("skips the argument when the function effect fails") {
            val events = mutableListOf<String>()
            programs(events, fail = true).forEach { result ->
                shouldThrow<IllegalStateException> { IO.narrow(result.run).unsafeRun() }.message shouldBe "function failed"
                events shouldBe listOf("function")
                events.clear()
            }
        }

        it("uses and retains the instance's dictionary for class-backed inputs") {
            val dictionary = WriterT.instance(io, reversed)
            val function = WriterT.writer(io, logType, Pair({ n: Int -> n + 1 }, StringMonoid("f")))
            val argument = WriterT.writer(io, logType, Pair(1, StringMonoid("a")))
            val applied = dictionary.ap(function, argument)
            val bound = dictionary.bind({ g -> dictionary.fmap(g, argument) }, function)

            listOf(applied, bound).forEach {
                val result = WriterT.narrow(it)
                result.logMonoid shouldBe reversed
                shouldThrow<IllegalStateException> { result.type }
                IO.narrow(result.run).unsafeRun() shouldBe Pair(2, StringMonoid("af"))
            }
        }
    }
})
