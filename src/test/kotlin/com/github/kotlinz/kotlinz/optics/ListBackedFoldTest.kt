package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListBackedFoldTest : DescribeSpec({
  describe("A list-backed Fold") {
    val each = Fold { xs: List<Int> -> xs }
    val strings = MonoidOf.from(StringMonoid::class.java)
    val lists = MonoidOf.from(ListMonoid::class.java)

    it("should concatenate large numbers of singleton strings and lists in focus order") {
      val input = List(100_000) { it }

      each.foldMapOf(strings, { StringMonoid((it % 10).toString()) }, input).value shouldBe "0123456789".repeat(10_000)
      each.foldMapOf(lists, { ListMonoid(listOf(it)) }, input).value shouldBe input
    }

    it("should start fresh on every invocation of the same Forget") {
      val join = each.runFold(strings, Forget { StringMonoid(it.toString()) })
      val collect = each.runFold(lists, Forget { ListMonoid(listOf(it)) })
      val first = collect(listOf(3, 1))

      join(listOf(3, 1)).value shouldBe "31"
      join(emptyList()) shouldBe strings.empty
      collect(emptyList()) shouldBe lists.empty
      join(listOf(2)).value shouldBe "2"
      collect(listOf(2)).value shouldBe listOf(2)
      first.value shouldBe listOf(3, 1)
    }

    it("should use a custom dictionary from left to right even for StringMonoid values") {
      val calls = mutableListOf<Pair<String, String>>()
      val prepend = MonoidOf(StringMonoid("")) { acc, next ->
        calls.add(acc.value to next.value)
        StringMonoid(next.value + acc.value)
      }

      each.foldMapOf(prepend, { StringMonoid(it.toString()) }, listOf(3, 1, 2)).value shouldBe "213"
      calls shouldBe listOf("" to "3", "3" to "1", "13" to "2")
    }
  }
})
