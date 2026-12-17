package com.github.kotlinz.kotlinz

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.rws.RWS
import com.github.kotlinz.kotlinz.data.rwst.RWST
import com.github.kotlinz.kotlinz.data.writer.Writer
import com.github.kotlinz.kotlinz.data.writert.WriterT
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class LogConstructionTest : FunSpec({
    val identity = object : IdentityMonad {}
    val type = String::class.java

    test("Writer rejects a plain log class at construction") {
        rejectsPlainLog { Writer(type, Pair(1, "a")) }
    }

    test("WriterT rejects a plain log class at construction") {
        rejectsPlainLog { WriterT(identity, type, Identity(Pair(1, "a"))) }
    }

    test("RWS rejects a plain log class at construction") {
        rejectsPlainLog { RWS(type) { r: Int, s: Int -> Triple(r, s, "a") } }
    }

    test("RWST rejects a plain log class at construction") {
        rejectsPlainLog { RWST(identity, type) { r: Int, s: Int -> Identity(Triple(r, s, "a")) } }
    }

    test("an explicit dictionary combines plain string logs in order") {
        val logs = MonoidOf("") { a, b -> a + b }
        val start = Writer(logs, Pair(1, "a"))

        (start bind { Writer(logs, Pair(it + 1, "b")) }).run shouldBe Pair(2, "ab")
    }
})

private fun rejectsPlainLog(construct: () -> Unit) {
    val error = shouldThrow<IllegalArgumentException> { construct() }
    error.message shouldBe "Log class java.lang.String must implement Monoid. Supply a MonoidOf dictionary for plain log types."
}
