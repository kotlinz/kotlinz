package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TraversalFoldMapTest : DescribeSpec({
  describe("Traversal.foldMapOf") {
    val each = Traversal.list<Int, Int>()
    val eachK = Traversal.listK<Int, Int>()
    val strings = MonoidOf.from(StringMonoid::class.java)
    val lists = MonoidOf.from(ListMonoid::class.java)

    it("should concatenate large lists of singleton contributions in focus order") {
      val input = List(100_000) { it }
      val digit = { n: Int -> StringMonoid((n % 10).toString()) }
      val singleton = { n: Int -> ListMonoid(listOf(n)) }
      val digits = "0123456789".repeat(10_000)

      each.foldMapOf(strings, digit, input).value shouldBe digits
      eachK.foldMapOf(strings, digit, ListK(input)).value shouldBe digits
      each.foldMapOf(lists, singleton, input).value shouldBe input
      eachK.foldMapOf(lists, singleton, ListK(input)).value shouldBe input
    }

    it("should keep repeated reductions independent across empty and nested inputs") {
      val nested = Traversal.list<ListK<Int>, ListK<Int>>() andThen eachK
      val text = nested.runFold(strings, Forget { StringMonoid("[$it]") })
      val items = nested.runFold(lists, Forget { ListMonoid(listOf(it, -it)) })
      val input = listOf(listKOf(3, 1), listKOf(), listKOf(2))

      text.run(input) shouldBe StringMonoid("[3][1][2]")
      val first = items.run(input)
      text.run(emptyList()) shouldBe strings.empty
      items.run(listOf(listKOf())) shouldBe lists.empty
      text.run(listOf(listKOf(4))) shouldBe StringMonoid("[4]")
      items.run(listOf(listKOf(4))) shouldBe ListMonoid(listOf(4, -4))
      first shouldBe ListMonoid(listOf(3, -3, 1, -1, 2, -2))
    }

    it("should preserve the right fold for custom dictionaries over StringMonoid") {
      val calls = mutableListOf<Pair<String, String>>()
      val reverse = MonoidOf(StringMonoid("")) { left, right ->
        calls.add(left.value to right.value)
        StringMonoid(right.value + left.value)
      }

      each.foldMapOf(reverse, { StringMonoid(it.toString()) }, listOf(3, 1, 2)) shouldBe StringMonoid("213")
      calls shouldBe listOf("2" to "", "1" to "2", "3" to "21")
    }
  }
})
