package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.law.AlignLaw
import com.github.kotlinz.kotlinz.law.SemialignLaw
import com.github.kotlinz.kotlinz.law.ZipLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

class ListKAlignTest : DescribeSpec({
    describe("ListK") {
        val xs = listKOf(1, 2, 3)
        val ys = listKOf(10)
        val zs = listKOf(100, 200)
        val empty = listKOf<Int>()

        context("as Semialign") {
            val law = SemialignLaw(object : ListKSemialign {})

            it("should satisfy laws") {
                law.assertSatisfyingSemialignLaw(xs, ys, zs, { it + 1 }, { it * 2 })
                law.assertSatisfyingSemialignLaw(empty, xs, ys, { it + 1 }, { it * 2 })
            }

            it("should keep the leftover elements of the longer list") {
                (listKOf(1, 2) align listKOf("a")) shouldBe listKOf(Ior.both(1, "a"), Ior.left(2))
                (listKOf(1) align listKOf("a", "b")) shouldBe listKOf(Ior.both(1, "a"), Ior.right("b"))
            }

            it("should alignWith a function") {
                listKOf(1, 2).alignWith(listKOf(10)) { i -> if (i is Ior.Both) i.left + i.right else -1 } shouldBe listKOf(11, -1)
            }

            it("should use the alignWith override when aligning") {
                val semialign = object : ListKSemialign {
                    override fun <A, B, C> alignWith(
                        f: (Ior<A, B>) -> C,
                        a: K1<ListK.T, A>,
                        b: K1<ListK.T, B>
                    ): ListK<C> = ListK(super.alignWith(f, a, b).value.reversed())
                }

                semialign.align(xs, ys) shouldBe listKOf(Ior.left(3), Ior.left(2), Ior.both(1, 10))
            }

            it("should preserve the original values when callbacks clear the source lists") {
                val left = LinkedList(listOf(1, 2))
                val right = LinkedList(listOf(10, 20, 30))

                left.toListK().alignWith(right.toListK()) {
                    left.clear()
                    right.clear()
                    it
                } shouldBe listKOf(Ior.both(1, 10), Ior.both(2, 20), Ior.right(30))
            }

            it("should align linked lists in order without indexed reads") {
                val short = linkedListOf(null, 2)
                val long = linkedListOf(10, null, 30, null)
                val leftAligned = listOf<Ior<Int?, Int?>>(
                    Ior.both(10, null), Ior.both(null, 2), Ior.left(30), Ior.left(null)
                )
                val rightAligned = listOf<Ior<Int?, Int?>>(
                    Ior.both(null, 10), Ior.both(2, null), Ior.right(30), Ior.right(null)
                )

                alignLists(long, short) shouldBe leftAligned
                alignLists(short, long) shouldBe rightAligned

                (long.toListK() align short.toListK()) shouldBe leftAligned.toListK()

                val aligned = mutableListOf<Ior<Int?, Int?>>()
                short.toListK().alignWith(long.toListK()) {
                    aligned.add(it)
                    aligned.size
                } shouldBe listKOf(1, 2, 3, 4)
                aligned shouldBe rightAligned
            }

            it("should align a singleton linked list without indexed reads") {
                val values = linkedListOf(1)
                alignLists(values, emptyList<Int>()) shouldBe listOf(Ior.left(1))

                val singleton = values.toListK()
                (singleton align empty) shouldBe listKOf(Ior.left(1))
                singleton.alignWith(empty) { it } shouldBe listKOf(Ior.left(1))
            }
        }

        context("as Align") {
            val law = AlignLaw(object : ListKAlign {})

            it("should satisfy laws") {
                law.assertSatisfyingAlignLaw(xs)
                law.assertSatisfyingAlignLaw(empty)
            }

            it("should expose nil") { ListK.nil<Int>() shouldBe empty }
        }

        context("as Zip") {
            val law = ZipLaw(object : ListKZip {})

            it("should satisfy laws") {
                law.assertSatisfyingZipLaw(xs, ys, zs)
                law.assertSatisfyingZipLaw(empty, xs, ys)
            }

            it("should truncate to the shorter list") {
                (listKOf(1, 2) zip listKOf("a")) shouldBe listKOf(Pair(1, "a"))
                xs.zipWith(zs) { a, b -> a + b } shouldBe listKOf(101, 202)
            }
        }
    }
})

private fun <A> linkedListOf(vararg values: A): List<A> =
    object : LinkedList<A>(values.asList()) {
        override fun get(index: Int): A = error("Unexpected indexed read at $index")
    }
