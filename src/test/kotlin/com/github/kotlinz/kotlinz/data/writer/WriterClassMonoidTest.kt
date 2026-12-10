package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.writert.WriterT
import com.github.kotlinz.kotlinz.data.writert.WriterTMonad
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.Monad
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterClassMonoidTest : DescribeSpec({
    val logClass = CombineOnlyLog::class.java
    val first = CombineOnlyLog("first")
    val second = CombineOnlyLog("second")
    val combined = CombineOnlyLog("firstsecond")

    describe("Class-backed Writer") {
        val instance = object : WriterMonad<CombineOnlyLog> {
            override val type = logClass
        }

        it("retains the class-based JVM constructor") {
            val constructor = Writer::class.java.getConstructor(Class::class.java, Pair::class.java)
            @Suppress("UNCHECKED_CAST")
            val writer = constructor.newInstance(logClass, Pair(1, first)) as Writer<CombineOnlyLog, Int>

            writer.type shouldBe logClass
            (writer bind { Writer(logClass, Pair(it + 1, second)) }).run shouldBe Pair(2, combined)
        }

        it("ap combines logs without evaluating the identity") {
            val function = Writer(logClass, Pair({ n: Int -> n + 1 }, first))
            val argument = Writer(logClass, Pair(1, second))

            instance.ap(function, argument).run shouldBe Pair(2, combined)
        }

        it("bind combines logs without evaluating the identity") {
            val start = Writer(logClass, Pair(1, first))

            instance.bind({ Writer(logClass, Pair(it + 1, second)) }, start).run shouldBe Pair(2, combined)
        }
    }

    describe("Class-backed WriterT") {
        val identity = object : IdentityMonad {}
        val instance = object : WriterTMonad<Identity.T, CombineOnlyLog> {
            override val monad = identity
            override val type = logClass
        }

        it("retains the class-based JVM constructor") {
            val constructor = WriterT::class.java.getConstructor(Monad::class.java, Class::class.java, K1::class.java)
            @Suppress("UNCHECKED_CAST")
            val writer = constructor.newInstance(identity, logClass, Identity(Pair(1, first)))
                as WriterT<Identity.T, CombineOnlyLog, Int>

            writer.type shouldBe logClass
            val result = writer bind { WriterT.writer(identity, logClass, Pair(it + 1, second)) }
            result.run shouldBe Identity(Pair(2, combined))
        }

        it("ap combines logs without evaluating the identity") {
            val function = WriterT.writer(identity, logClass, Pair({ n: Int -> n + 1 }, first))
            val argument = WriterT.writer(identity, logClass, Pair(1, second))

            instance.ap(function, argument).run shouldBe Identity(Pair(2, combined))
        }

        it("bind combines logs without evaluating the identity") {
            val start = WriterT.writer(identity, logClass, Pair(1, first))
            val result = instance.bind({ WriterT.writer(identity, logClass, Pair(it + 1, second)) }, start)

            result.run shouldBe Identity(Pair(2, combined))
        }

        it("lift skips the identity when the base monad has no value") {
            val maybe = object : MaybeMonad {}

            WriterT.lift(maybe, logClass, Maybe.None<Int>()).run shouldBe Maybe.None<Pair<Int, CombineOnlyLog>>()
        }
    }
}) {
    data class CombineOnlyLog(val value: String = "") : Monoid<String, CombineOnlyLog> {
        override fun op(a: CombineOnlyLog, b: CombineOnlyLog): CombineOnlyLog = CombineOnlyLog(a.value + b.value)
        override fun mzero(): CombineOnlyLog = error("Unexpected identity evaluation")
    }
}
