package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.lazylist.LazyList
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.state.StateMonad
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.get
import com.github.kotlinz.kotlinz.data.state.put
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class FxReplayTest : DescribeSpec({
    describe("ListK.fx") {
        it("should replay 10,000 singleton ListK binds without overflowing the stack") {
            val one = listKOf(1)
            val result = ListK.fx {
                var total = 0
                repeat(10_000) { total += one.bind() }
                total
            }
            result shouldBe listKOf(10_000)
        }

        it("should build every combination of ListK values") {
            val result = ListK.fx {
                val a = listKOf(1, 2).bind()
                val b = listKOf("x", "y").bind()
                "$a$b"
            }
            result shouldBe listKOf("1x", "1y", "2x", "2y")
        }

        it("should replay shared prefixes in order for each ListK branch") {
            val result = ListK.fx {
                val prefix = (0 until 7).map { listKOf(it).bind() }
                val a = listKOf("first", null).bind()
                val b = listKOf(10, 20).bind()
                Triple(prefix, a, b)
            }
            val prefix = (0 until 7).toList()
            result shouldBe listKOf(
                Triple(prefix, "first", 10),
                Triple(prefix, "first", 20),
                Triple(prefix, null, 10),
                Triple(prefix, null, 20)
            )
        }

        it("should finish deeper ListK branches before shorter siblings") {
            val result = ListK.fx {
                val a = listKOf(1, 2).bind()
                if (a == 1) listKOf(10, 11).bind() else a
            }
            result shouldBe listKOf(10, 11, 2)
        }

        it("should drop branches bound to an empty ListK") {
            val result = ListK.fx {
                val a = listKOf(1, 2, 3).bind()
                if (a % 2 == 0) listKOf<Unit>().bind()
                a
            }
            result shouldBe listKOf(1, 3)
        }

        it("should keep bound values that are lists themselves") {
            ListK.fx { listKOf(listOf(1, 2), listOf(3)).bind() } shouldBe listKOf(listOf(1, 2), listOf(3))
        }
    }

    describe("fxReplay") {
        it("should build every combination of NonEmptyList values") {
            val result = NonEmptyList.fx {
                val a = nonEmptyListOf(1, 2).bind()
                val b = nonEmptyListOf(10, 20).bind()
                a + b
            }
            result shouldBe nonEmptyListOf(11, 21, 12, 22)
        }

        it("should work with single-shot monads too") {
            val result = (object : MaybeMonad {}).fxReplay {
                Maybe.Just(1).bind() + Maybe.Just(2).bind()
            }
            result shouldBe Maybe.Just(3)
        }

        it("should allow running lazy monads repeatedly") {
            val counter = State.narrow((object : StateMonad<Int> {}).fxReplay {
                val n = get<Int>().bind()
                val next = State<Int, Int> { state -> Pair(state * 2, state + n) }.bind()
                put(next + n).bind()
                n to next
            })
            counter.run(1) shouldBe Pair(1 to 2, 3)
            counter.run(7) shouldBe Pair(7 to 14, 21)
        }

        it("should preserve sibling values when lazy branches are forced separately") {
            val branches = LazyList.fx {
                val prefix = lazyListOf("prefix").bind()
                val branch = lazyListOf(1, 2).bind()
                val suffix = lazyListOf(branch * 10, branch * 100).bind()
                Triple(prefix, branch, suffix)
            }.asSequence().iterator()

            branches.next() shouldBe Triple("prefix", 1, 10)
            branches.next() shouldBe Triple("prefix", 1, 100)
            branches.next() shouldBe Triple("prefix", 2, 20)
            branches.next() shouldBe Triple("prefix", 2, 200)
            branches.hasNext() shouldBe false
        }

        it("should agree with nested bind on ListK") {
            val monad = object : ListKMonad {}
            val viaFx = monad.fxReplay { listKOf(1, 2).bind() * listKOf(3, 4).bind() }
            val viaBind = listKOf(1, 2) bind { a -> listKOf(3, 4) bind { b -> listKOf(a * b) } }
            viaFx shouldBe viaBind
        }
    }
})
