package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListBackedFoldTest : DescribeSpec({
  describe("a list-backed Fold") {
    val each = Fold { xs: List<Int> -> xs }
    val strings = MonoidOf.from(StringMonoid::class.java)
    val lists = MonoidOf.from(ListMonoid::class.java)

    it("should concatenate large sequences of singleton strings and lists in focus order") {
      val input = List(100_000) { it }

      each.foldMapOf(strings, { StringMonoid((it % 10).toString()) }, input).value shouldBe "0123456789".repeat(10_000)
      each.foldMapOf(lists, { ListMonoid(listOf(it)) }, input).value shouldBe input
    }

    it("should start each invocation of the same Forget with an empty builder") {
      val text = each.runFold(strings, Forget { StringMonoid(it.toString()) })
      val items = each.runFold(lists, Forget { ListMonoid(listOf(it)) })

      text.run(listOf(3, 1)) shouldBe StringMonoid("31")
      val first = items.run(listOf(3, 1))
      first shouldBe ListMonoid(listOf(3, 1))
      text.run(emptyList()) shouldBe strings.empty
      items.run(emptyList()) shouldBe lists.empty
      text.run(listOf(2)) shouldBe StringMonoid("2")
      items.run(listOf(2)) shouldBe ListMonoid(listOf(2))
      first.value shouldBe listOf(3, 1)
    }

    it("should combine custom dictionaries from left to right even for StringMonoid values") {
      val calls = mutableListOf<Pair<String, String>>()
      val reverse = MonoidOf(StringMonoid("")) { left, right ->
        calls.add(left.value to right.value)
        StringMonoid(right.value + left.value)
      }

      each.foldMapOf(reverse, { StringMonoid(it.toString()) }, listOf(3, 1, 2)) shouldBe StringMonoid("213")
      calls shouldBe listOf("" to "3", "3" to "1", "13" to "2")
    }
  }
})
