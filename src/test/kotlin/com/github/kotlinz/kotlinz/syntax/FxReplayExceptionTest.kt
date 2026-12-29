package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class FxReplayExceptionTest : DescribeSpec({
    describe("NonEmptyList.fx") {
        it("should propagate a later branch failure past a handler around bind") {
            val failure = IllegalStateException("boom")
            val thrown = shouldThrow<IllegalStateException> {
                NonEmptyList.fx {
                    val x = try {
                        nonEmptyListOf(1, 2).bind()
                    } catch (_: IllegalStateException) {
                        0
                    }
                    if (x == 2) throw failure
                    x
                }
            }
            (thrown === failure) shouldBe true
        }

        it("should recover only the throwing branch and keep duplicate siblings in order") {
            val result = NonEmptyList.fx {
                val x = nonEmptyListOf(1, 2, 1, 3).bind()
                try {
                    if (x == 2) error("boom")
                    x
                } catch (_: IllegalStateException) {
                    0
                }
            }
            result shouldBe nonEmptyListOf(1, 0, 1, 3)
        }
    }

    describe("fxReplay") {
        it("should propagate a nested ListK branch failure past an earlier bind handler") {
            val failure = IllegalStateException("boom")
            val thrown = shouldThrow<IllegalStateException> {
                (object : ListKMonad {}).fxReplay {
                    val x = try {
                        listKOf(1, 2).bind()
                    } catch (_: IllegalStateException) {
                        0
                    }
                    val y = listKOf(3, 4).bind()
                    if (x == 2 && y == 4) throw failure
                    x + y
                }
            }
            (thrown === failure) shouldBe true
        }
    }
})
