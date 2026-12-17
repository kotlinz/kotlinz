package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.accumt.AccumT
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.iort.IorT
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.rwst.RWST
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.data.writert.WriterT
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TransformerFxReplayTest : DescribeSpec({
    describe("fxReplay over ListK") {
        val list = object : ListKMonad {}
        val log = MonoidOf("") { a, b -> a + b }
        val type = StringMonoid::class.java

        it("keeps WriterT logs in branch order across two choices") {
            val program = WriterT.fxReplay(list, log) {
                val x = WriterT.lift(list, log, listKOf(1, 2)).bind()
                WriterT.tell(list, log, "x=$x").bind()
                val y = WriterT.lift(list, log, listKOf(3, 4)).bind()
                WriterT.tell(list, log, ",y=$y").bind()
                x * y
            }
            program.run shouldBe listKOf(3 to "x=1,y=3", 4 to "x=1,y=4", 6 to "x=2,y=3", 8 to "x=2,y=4")
        }

        it("preserves the WriterT monoid class and each branch's log") {
            val program = WriterT.fxReplay(list, type) {
                val x = WriterT.lift(list, type, listKOf(1, 2)).bind()
                WriterT.tell(list, type, StringMonoid("x=$x")).bind()
                x * 10
            }
            program.type shouldBe type
            program.run shouldBe listKOf(10 to StringMonoid("x=1"), 20 to StringMonoid("x=2"))
        }

        it("threads RWST state and logs independently under the same environment") {
            val program = RWST.fxReplay<ListK.T, String, String, Int, Int>(list, log) {
                val x = RWST.lift<ListK.T, String, String, Int, Int>(list, log, listKOf(1, 2)).bind()
                val prefix = RWST.ask<ListK.T, String, String, Int>(list, log).bind()
                RWST.tell<ListK.T, String, String, Int>(list, log, "$prefix$x").bind()
                RWST.modify<ListK.T, String, String, Int>(list, log) { it + x }.bind()
                x * 10
            }
            program.run("x=", 5) shouldBe listKOf(Triple(10, 6, "x=1"), Triple(20, 7, "x=2"))
        }

        it("preserves state and logs from class-backed RWST branches") {
            val program = RWST.fxReplay<ListK.T, Unit, StringMonoid, Int, Int>(list, type) {
                val x = RWST(list, type) { _: Unit, s: Int ->
                    listKOf(Triple(1, s + 1, StringMonoid("a")), Triple(2, s + 2, StringMonoid("b")))
                }.bind()
                x * 10
            }
            program.run(Unit, 0) shouldBe listKOf(Triple(10, 1, StringMonoid("a")), Triple(20, 2, StringMonoid("b")))
        }

        it("keeps dictionary-backed AccumT output separate across branches") {
            val program = AccumT.fxReplay(list, log) {
                AccumT.add(list, log, "x=").bind()
                val x = AccumT.lift(list, log, listKOf("a", "b")).bind()
                AccumT.add(list, log, x).bind()
                AccumT.look(list, log).bind()
            }
            program.run(">") shouldBe listKOf(">x=a" to "x=a", ">x=b" to "x=b")
        }

        it("lets AccumT read the initial input but returns only each branch's new output") {
            val program = AccumT.fxReplay(list, type) {
                val x = AccumT.lift(list, type, listKOf("a", "b")).bind()
                AccumT.add(list, type, StringMonoid(x)).bind()
                AccumT.look(list, type).bind()
            }
            program.run(StringMonoid(">")) shouldBe listKOf(
                StringMonoid(">a") to StringMonoid("a"), StringMonoid(">b") to StringMonoid("b")
            )
        }

        it("combines IorT warnings in branch order with a dictionary") {
            val warnings = SemigroupOf<String> { a, b -> "$a;$b" }
            val program = IorT.fxReplay(list, warnings) {
                IorT.both(list, warnings, "first", Unit).bind()
                IorT(list, warnings, listKOf<Ior<String, Int>>(Ior.Both("second", 1), Ior.Left("stop"))).bind()
            }
            program.run shouldBe listKOf<Ior<String, Int>>(Ior.Both("first;second", 1), Ior.Left("first;stop"))
        }

        it("stops only the Left branch and combines warnings within each IorT branch") {
            val branches = listKOf<Ior<StringMonoid, Int>>(
                Ior.Both(StringMonoid("a"), 1), Ior.Left(StringMonoid("stop")), Ior.Right(2)
            )
            val program = IorT.fxReplay(list, type) {
                val x = IorT(list, type, branches).bind()
                if (x == 1) IorT.both(list, type, StringMonoid("b"), Unit).bind()
                x * 10
            }
            program.run shouldBe listKOf<Ior<StringMonoid, Int>>(
                Ior.Both(StringMonoid("ab"), 10), Ior.Left(StringMonoid("stop")), Ior.Right(20)
            )
        }
    }
})
