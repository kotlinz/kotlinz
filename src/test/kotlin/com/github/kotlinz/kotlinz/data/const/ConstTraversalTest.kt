package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ConstTraversalTest : DescribeSpec({
  val lists = ConstApplicative.from(MonoidOf.from(ListMonoid::class.java))
  val strings = object : ConstApplicative<StringMonoid> {
    override val type = StringMonoid::class.java
  }

  describe("Const traversal") {
    val input = (0 until 100_000).toList()

    it("collects ListK summaries in input order while evaluating right to left") {
      val calls = mutableListOf<Int>()
      val result = ListK(input).traverse(lists) { n ->
        calls.add(n)
        Const<ListMonoid, Unit>(ListMonoid(listOf(n)))
      }

      calls shouldBe input.asReversed()
      Const.narrow(result).value.value shouldBe input
    }

    it("concatenates Chain summaries in input order while evaluating right to left") {
      val calls = mutableListOf<Int>()
      val result = Chain.fromList(input).traverse(strings) { n ->
        calls.add(n)
        Const<StringMonoid, Unit>(StringMonoid("$n,"))
      }

      calls shouldBe input.asReversed()
      Const.narrow(result).value.value shouldBe input.joinToString("") { "$it," }
    }

    it("returns the identity without evaluating either empty traversal") {
      val list = ListK(emptyList<Int>()).traverse<K1<Const.T, StringMonoid>, Unit>(strings) { error("unexpected callback") }
      val chain = Chain.empty<Int>().traverse<K1<Const.T, ListMonoid>, Unit>(lists) { error("unexpected callback") }

      Const.narrow(list).value shouldBe StringMonoid("")
      Const.narrow(chain).value shouldBe ListMonoid(emptyList<Int>())
    }

    it("snapshots each list before the next callback reuses the buffer") {
      val buffer = mutableListOf<Int>()
      val result = chainOf(1, 2, 3).traverse(Const.applicative(ListMonoid::class.java)) { n ->
        buffer.clear()
        buffer.addAll(listOf(n, -n))
        Const<ListMonoid, Unit>(ListMonoid(buffer))
      }

      Const.narrow(result).value.value shouldBe listOf(1, -1, 2, -2, 3, -3)
    }

    it("uses custom dictionary operations even for built-in summary types") {
      val reverse = MonoidOf(StringMonoid("")) { a, b -> StringMonoid(b.value + a.value) }
      val result = ListK(listOf(1, 2, 3)).traverse(ConstApplicative.from(reverse)) { n ->
        Const<StringMonoid, Unit>(StringMonoid("$n"))
      }

      Const.narrow(result).value shouldBe StringMonoid("321")
    }

    it("honors class-backed ap overrides") {
      val custom = object : ConstApplicative<StringMonoid> {
        override val type = strings.type
        override fun <A, B> ap(f: K1<K1<Const.T, StringMonoid>, (A) -> B>, v: K1<K1<Const.T, StringMonoid>, A>): Const<StringMonoid, B> =
          Const(StringMonoid("[${super.ap(f, v).value.value}]"))
      }
      val result = chainOf(1, 2).traverse(custom) { n -> Const<StringMonoid, Unit>(StringMonoid("$n")) }

      Const.narrow(result).value shouldBe StringMonoid("[1[2]]")
    }
  }
})
