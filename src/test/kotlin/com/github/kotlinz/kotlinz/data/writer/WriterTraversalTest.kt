package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterTraversalTest : DescribeSpec({
  val lists = MonoidOf.from(ListMonoid::class.java)
  val strings = object : WriterMonad<StringMonoid> {
    override val type = StringMonoid::class.java
  }

  describe("Writer traversal") {
    val input = (0 until 100_000).toList()

    it("collects ListK values and dictionary logs in order while evaluating right to left") {
      val calls = mutableListOf<Int>()
      val result = Writer.narrow(ListK(input).traverse(Writer.instance(lists)) { n ->
        calls.add(n)
        Writer.writer(lists, n + 1 to ListMonoid(listOf(n)))
      })

      calls shouldBe input.asReversed()
      ListK.narrow(result.run.first).value shouldBe input.map { it + 1 }
      result.run.second.value shouldBe input
      result.logMonoid shouldBe lists
    }

    it("collects Chain values and class-backed string logs in order while evaluating right to left") {
      val calls = mutableListOf<Int>()
      val result = Writer.narrow(Chain.fromList(input).traverse(strings) { n ->
        calls.add(n)
        Writer(strings.type, n + 1 to StringMonoid("$n,"))
      })

      calls shouldBe input.asReversed()
      Chain.narrow(result.run.first).toList() shouldBe input.map { it + 1 }
      result.run.second.value shouldBe input.joinToString("") { "$it," }
      result.type shouldBe strings.type
    }

    it("returns the identity without evaluating either empty traversal") {
      val list = ListK(emptyList<Int>()).traverse<K1<Writer.T, StringMonoid>, Int>(strings) { error("unexpected callback") }
      val chain = Chain.empty<Int>().traverse<K1<Writer.T, ListMonoid>, Int>(Writer.instance(lists)) { error("unexpected callback") }

      Writer.narrow(list).run shouldBe (ListK(emptyList<Int>()) to StringMonoid(""))
      Writer.narrow(chain).run shouldBe (Chain.empty<Int>() to ListMonoid(emptyList<Int>()))
    }

    it("snapshots each list contribution before the next callback") {
      val buffer = mutableListOf<Int>()
      val result = Writer.narrow(chainOf(1, 2, 3).traverse(Writer.instance(lists)) { n ->
        buffer.clear()
        buffer.addAll(listOf(n, -n))
        Writer.writer(lists, n to ListMonoid(buffer))
      })

      result.run.second.value shouldBe listOf(1, -1, 2, -2, 3, -3)
    }

    it("uses the applicative dictionary even when callbacks return class-backed logs") {
      val reverse = MonoidOf(StringMonoid("")) { a, b -> StringMonoid(b.value + a.value) }
      val result = Writer.narrow(ListK(listOf(1, 2, 3)).traverse(Writer.instance(reverse)) { n ->
        Writer(strings.type, n to StringMonoid(n.toString()))
      })

      result.run.second shouldBe StringMonoid("321")
      result.logMonoid shouldBe reverse
    }

    it("honors class-backed ap overrides") {
      val custom = object : WriterMonad<StringMonoid> {
        override val type = strings.type
        override fun <A, B> ap(f: K1<K1<Writer.T, StringMonoid>, (A) -> B>, v: K1<K1<Writer.T, StringMonoid>, A>): Writer<StringMonoid, B> =
          super.ap(f, v).mapRun { (value, log) -> value to StringMonoid("[${log.value}]") }
      }
      val result = Writer.narrow(chainOf(1, 2).traverse(custom) { n -> Writer(strings.type, n to StringMonoid("$n")) })

      result.run.second shouldBe StringMonoid("[1[2]]")
    }
  }
})
