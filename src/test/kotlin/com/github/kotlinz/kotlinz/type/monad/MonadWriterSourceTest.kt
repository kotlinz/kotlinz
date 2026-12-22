package com.github.kotlinz.kotlinz.type.monad

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.rws.RWS
import com.github.kotlinz.kotlinz.data.rws.RWSMonadWriterWithMonoid
import com.github.kotlinz.kotlinz.data.rwst.RWST
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadWriterWithMonoid
import com.github.kotlinz.kotlinz.data.writer.Writer
import com.github.kotlinz.kotlinz.data.writert.WriterT
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class MonadWriterSourceTest : DescribeSpec({
    val append = MonoidOf("") { a, b -> a + b }
    val prepend = MonoidOf("") { a, b -> b + a }
    val io = object : IOMonad {}
    val identity = { w: String -> w }
    val uppercase = { w: String -> w.uppercase() }
    val transformations = listOf(identity to "ba", uppercase to "bA")

    it("keeps the source Writer's log order after listen and pass") {
        val instance = Writer.instance(append)
        val source = Writer(prepend, Pair(1, "a"))
        val listened = Writer.narrow(instance.listen(source))
        (listened bind { Writer(append, Pair(it, "b")) }).run shouldBe Pair(Pair(1, "a"), "ba")

        transformations.forEach { (transform, expected) ->
            val passed = Writer.narrow(instance.pass(source fmap { Pair(it, transform) }))
            (passed bind { Writer(append, Pair(it, "b")) }).run shouldBe Pair(1, expected)
        }
    }

    it("keeps WriterT log order and runs the source IO once per run") {
        var calls = 0
        val instance = WriterT.instance(io, append)
        val source = WriterT(io, prepend, IO { Pair(++calls, "a") })
        val listened = WriterT.narrow(instance.listen(source))
        val result = listened bind { WriterT.writer(io, append, Pair(it, "b")) }
        calls shouldBe 0
        IO.narrow(result.run).unsafeRun() shouldBe Pair(Pair(1, "a"), "ba")

        transformations.forEachIndexed { index, (transform, expected) ->
            val passed = WriterT.narrow(instance.pass(source fmap { Pair(it, transform) }))
            val next = passed bind { WriterT.writer(io, append, Pair(it, "b")) }
            IO.narrow(next.run).unsafeRun() shouldBe Pair(index + 2, expected)
        }
        calls shouldBe 3
    }

    it("keeps RWS log order and threads state once per run") {
        var calls = 0
        val instance = object : RWSMonadWriterWithMonoid<Int, String, Int> { override val logMonoid = append }
        val source = RWS(prepend) { r: Int, s: Int ->
            calls++
            Triple(r, s + 1, "a")
        }
        val listened = instance.listen(source) bind { instance.writer(Pair(it, "b")) }
        calls shouldBe 0
        listened.run(1, 2) shouldBe Triple(Pair(1, "a"), 3, "ba")

        transformations.forEach { (transform, expected) ->
            val passed = instance.pass(source fmap { Pair(it, transform) })
            (passed bind { instance.writer(Pair(it, "b")) }).run(1, 2) shouldBe Triple(1, 3, expected)
        }
        calls shouldBe 3
    }

    it("keeps RWST log order and threads state and IO once per run") {
        var calls = 0
        val instance = object : RWSTMonadWriterWithMonoid<IO.T, Int, String, Int> {
            override val monad = io
            override val logMonoid = append
        }
        val source = RWST(io, prepend) { r: Int, s: Int ->
            IO {
                calls++
                Triple(r, s + 1, "a")
            }
        }
        val listened = instance.listen(source) bind { instance.writer(Pair(it, "b")) }
        val result = listened.run(1, 2)
        calls shouldBe 0
        IO.narrow(result).unsafeRun() shouldBe Triple(Pair(1, "a"), 3, "ba")

        transformations.forEach { (transform, expected) ->
            val passed = instance.pass(source fmap { Pair(it, transform) })
            val next = passed bind { instance.writer(Pair(it, "b")) }
            IO.narrow(next.run(1, 2)).unsafeRun() shouldBe Triple(1, 3, expected)
        }
        calls shouldBe 3
    }

    it("retains class metadata through dictionary-backed instances") {
        val type = StringMonoid::class.java
        val logs = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
        val withTransform = { a: Int -> Pair(a, { w: StringMonoid -> w }) }
        val writer = Writer.instance(logs)
        val source = Writer.writer(type, Pair(1, StringMonoid("a")))
        Writer.narrow(writer.listen(source)).type shouldBe type
        Writer.narrow(writer.pass(source fmap withTransform)).type shouldBe type

        val writerT = WriterT.instance(io, logs)
        val lifted = WriterT.writer(io, type, source.run)
        WriterT.narrow(writerT.listen(lifted)).type shouldBe type
        WriterT.narrow(writerT.pass(lifted fmap withTransform)).type shouldBe type

        val rws = object : RWSMonadWriterWithMonoid<Int, StringMonoid, Int> { override val logMonoid = logs }
        val state = RWS.writer<Int, StringMonoid, Int, Int>(type, source.run)
        rws.listen(state).type shouldBe type
        rws.pass(state fmap withTransform).type shouldBe type

        val rwst = object : RWSTMonadWriterWithMonoid<IO.T, Int, StringMonoid, Int> {
            override val monad = io
            override val logMonoid = logs
        }
        val liftedState = RWST.writer<IO.T, Int, StringMonoid, Int, Int>(io, type, source.run)
        rwst.listen(liftedState).type shouldBe type
        rwst.pass(liftedState fmap withTransform).type shouldBe type
    }
})
