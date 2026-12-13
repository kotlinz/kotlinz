package com.github.kotlinz.kotlinz

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.rws.RWSMonadWriter
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadWriter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.lang.invoke.MethodHandles

class LogWriterBinaryCompatibilityTest : FunSpec({
    val bytecode = LogWriterBinaryCompatibilityTest::class.java.getResourceAsStream("LegacyLogWriterCaller.class.bin")
    val caller = MethodHandles.lookup().defineClass(checkNotNull(bytecode).use { it.readBytes() })

    test("RWS tell links from a caller compiled against the bounded log type") {
        val writer = object : RWSMonadWriter<Int, StringMonoid, Int> {
            override val type = StringMonoid::class.java
        }

        caller.getMethod("runRws", RWSMonadWriter::class.java).invoke(null, writer) shouldBe
            Triple(Unit, 5, StringMonoid("log"))
    }

    test("RWST tell links from a caller compiled against the bounded log type") {
        val writer = object : RWSTMonadWriter<Identity.T, Int, StringMonoid, Int> {
            override val monad = object : IdentityMonad {}
            override val type = StringMonoid::class.java
        }

        caller.getMethod("runRwst", RWSTMonadWriter::class.java).invoke(null, writer) shouldBe
            Identity(Triple(Unit, 5, StringMonoid("log")))
    }
})
