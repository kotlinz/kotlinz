package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.curried
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListKLiftingTest : DescribeSpec({
    val first = listKOf(1, 2)
    val second = listKOf("a", "b")
    val combine = { number: Int, letter: String -> "$number$letter" }

    describe("ListK lifting") {
        it("derives liftA2 from the active fmap and ap") {
            val calls = mutableListOf<String>()
            val instance = object : ListKApplicativeOps {
                override fun <A, B> fmap(f: (A) -> B, v: K1<ListK.T, A>): ListK<B> {
                    calls += "fmap"
                    return super.fmap(f, v)
                }

                override fun <A, B> ap(f: K1<ListK.T, (A) -> B>, v: K1<ListK.T, A>): ListK<B> {
                    calls += "ap"
                    return super.ap(f, v)
                }
            }

            val expected = instance.ap(instance.fmap(combine.curried(), first), second)
            calls.clear()

            instance.liftA2(combine)(first, second) shouldBe expected
            calls shouldBe listOf("fmap", "ap")
        }

        it("derives liftM2 from the active bind and fmap") {
            val calls = mutableListOf<String>()
            val instance = object : ListKMonadOps {
                override fun <A, B> bind(f: (A) -> K1<ListK.T, B>, v: K1<ListK.T, A>): ListK<B> {
                    calls += "bind"
                    return super.bind(f, v)
                }

                override fun <A, B> fmap(f: (A) -> B, v: K1<ListK.T, A>): ListK<B> {
                    calls += "fmap"
                    return super.fmap(f, v)
                }
            }

            val expected = instance.bind({ x -> instance.fmap({ y -> combine(x, y) }, second) }, first)
            val expectedCalls = calls.toList()
            calls.clear()

            instance.liftM2(combine)(first, second) shouldBe expected
            calls shouldBe expectedCalls
        }

        it("preserves companion return types and cartesian product order") {
            val unary = { number: Int -> number * 2 }
            val ternary = { number: Int, letter: String, suffix: Char -> "$number$letter$suffix" }
            val third = listKOf('!', '?')
            val mapped: ListK<Int> = ListK.liftA(unary)(first)
            val pairs: ListK<String> = ListK.liftA2(combine)(first, second)
            val triples: ListK<String> = ListK.liftA3(ternary)(first, second, third)

            mapped shouldBe listKOf(2, 4)
            pairs shouldBe listKOf("1a", "1b", "2a", "2b")
            triples shouldBe listKOf("1a!", "1a?", "1b!", "1b?", "2a!", "2a?", "2b!", "2b?")
            ListK.liftM(unary)(first) shouldBe mapped
            ListK.liftM2(combine)(first, second) shouldBe pairs
            ListK.liftM3(ternary)(first, second, third) shouldBe triples
        }
    }
})
