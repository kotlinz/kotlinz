package com.github.kotlinz.kotlinz.data

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.rws.RWS
import com.github.kotlinz.kotlinz.data.rws.RWSMonadReaderWithMonoid
import com.github.kotlinz.kotlinz.data.rwst.RWST
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadReaderWithMonoid
import com.github.kotlinz.kotlinz.data.writert.WriterT
import com.github.kotlinz.kotlinz.data.writert.WriterTMonadReader
import com.github.kotlinz.kotlinz.law.ReaderId
import com.github.kotlinz.kotlinz.law.TransformerBases.identity
import com.github.kotlinz.kotlinz.law.TransformerBases.readerT
import com.github.kotlinz.kotlinz.law.TransformerBases.runReader
import com.github.kotlinz.kotlinz.law.TransformerBases.w
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class LocalLogMonoidTest : DescribeSpec({
    val type = StringMonoid::class.java
    val forward = MonoidOf.from(type)
    val reverse = MonoidOf(w("")) { a, b -> w(b.value + a.value) }

    describe("RWS local") {
        val reader = object : RWSMonadReaderWithMonoid<Int, StringMonoid, Int> { override val logMonoid = forward }
        val source = RWS<Int, StringMonoid, Int, Int>(reverse) { r, s -> Triple(r, s + 1, w("a")) }

        it("keeps the source log order for subsequent binds") {
            val scoped = reader.local({ it }, source)
            (scoped bind { RWS.tell(forward, w("b")) }).run(3, 5) shouldBe Triple(Unit, 6, w("ba"))
        }

        it("retains the source log class") {
            reader.local({ it }, RWS.ask(type)).type shouldBe type
        }

        it("changes the environment once per run and threads the state and log") {
            var calls = 0
            val scoped = reader.local({ calls++; it + 1 }, source)
            repeat(2) { index ->
                scoped.run(3, 5) shouldBe Triple(4, 6, w("a"))
                calls shouldBe index + 1
            }
        }
    }

    describe("RWST local") {
        val reader = object : RWSTMonadReaderWithMonoid<Identity.T, Int, StringMonoid, Int> {
            override val monad = identity
            override val logMonoid = forward
        }
        val source = RWST<Identity.T, Int, StringMonoid, Int, Int>(identity, reverse) { r, s -> Identity(Triple(r, s + 1, w("a"))) }

        it("keeps the source log order for subsequent binds") {
            val scoped = reader.local({ it }, source)
            (scoped bind { RWST.tell(identity, forward, w("b")) }).run(3, 5) shouldBe Identity(Triple(Unit, 6, w("ba")))
        }

        it("retains the source log class") {
            reader.local({ it }, RWST.ask(identity, type)).type shouldBe type
        }

        it("changes the environment once per run and threads the state and log") {
            var calls = 0
            val scoped = reader.local({ calls++; it + 1 }, source)
            repeat(2) { index ->
                scoped.run(3, 5) shouldBe Identity(Triple(4, 6, w("a")))
                calls shouldBe index + 1
            }
        }
    }

    describe("WriterT local") {
        val reader = WriterT.monadReader(readerT, forward)
        val legacy = object : WriterTMonadReader<ReaderId, StringMonoid, Int> {
            override val monad = readerT
            override val type = type
        }
        val source = WriterT(readerT, reverse, readerT.reader { it to w("a") })

        it("keeps the source log order through both reader instances") {
            listOf(reader, legacy).forEach { instance ->
                val scoped = WriterT.narrow(instance.local({ it }, source))
                runReader((scoped bind { WriterT.tell(readerT, forward, w("b")) }).run) shouldBe Identity(Unit to w("ba"))
            }
        }

        it("retains the source log class") {
            WriterT.narrow(reader.local({ it }, WriterT.tell(readerT, type, w("a")))).type shouldBe type
        }

        it("changes the environment once per run and keeps the log") {
            var calls = 0
            val scoped = WriterT.narrow(reader.local({ calls++; it + 1 }, source))
            repeat(2) { index ->
                runReader(scoped.run) shouldBe Identity(4 to w("a"))
                calls shouldBe index + 1
            }
        }
    }
})
