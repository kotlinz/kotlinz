package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSSequencingTest : DescribeSpec({
    val type = StringMonoid::class.java
    val classBacked = object : RWSMonad<Int, StringMonoid, Int> { override val type = type }
    val reverse = MonoidOf(StringMonoid("")) { a, b -> StringMonoid(b.value + a.value) }
    val dictionaryBacked = RWSInstance<Int, StringMonoid, Int>(reverse)

    listOf(classBacked to "ab", dictionaryBacked to "ba").forEach { (monad, expectedLog) ->
        describe("RWS sequencing with log order $expectedLog") {
            it("ap runs the function, argument and application once per run") {
                val calls = mutableListOf<String>()
                val function = RWS<Int, StringMonoid, Int, (Int) -> Int>(type) { r, s ->
                    calls += "function($r,$s)"
                    val apply = { value: Int ->
                        calls += "apply($value)"
                        value * r
                    }
                    Triple(apply, s + 1, StringMonoid("a"))
                }
                val program = monad.ap(function, secondStep(calls))

                calls.size shouldBe 0
                program.run(2, 10) shouldBe Triple(22, 13, StringMonoid(expectedLog))
                calls shouldBe listOf("function(2,10)", "second(2,11)", "apply(11)")
                calls.clear()
                program.run(3, 4) shouldBe Triple(15, 8, StringMonoid(expectedLog))
                calls shouldBe listOf("function(3,4)", "second(3,5)", "apply(5)")
            }

            it("join runs the outer and inner computations once per run") {
                val calls = mutableListOf<String>()
                val outer = RWS<Int, StringMonoid, Int, K1<K3<RWS.T, Int, StringMonoid, Int>, Int>>(type) { r, s ->
                    calls += "outer($r,$s)"
                    Triple(secondStep(calls), s + 1, StringMonoid("a"))
                }
                val program = monad.join(outer)

                calls.size shouldBe 0
                program.run(2, 10) shouldBe Triple(11, 13, StringMonoid(expectedLog))
                calls shouldBe listOf("outer(2,10)", "second(2,11)")
                calls.clear()
                program.run(3, 4) shouldBe Triple(5, 8, StringMonoid(expectedLog))
                calls shouldBe listOf("outer(3,4)", "second(3,5)")
            }
        }
    }
})

private fun secondStep(calls: MutableList<String>) =
    RWS<Int, StringMonoid, Int, Int>(StringMonoid::class.java) { r, s ->
        calls += "second($r,$s)"
        Triple(s, s + r, StringMonoid("b"))
    }
