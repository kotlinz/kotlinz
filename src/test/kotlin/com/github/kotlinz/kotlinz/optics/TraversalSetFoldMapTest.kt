package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe

class TraversalSetFoldMapTest : DescribeSpec({
  describe("Traversal.foldMapOf with sets and multisets") {
    val each = Traversal.listK<Int, Int>()
    val sets = setDictionary<Int>()
    val multisets = multisetDictionary<Int>()

    it("keeps first-seen order and starts fresh on each composed traversal") {
      val nested = Traversal.list<ListK<Int>, ListK<Int>>() andThen each
      val elements = nested.runFold(sets, Forget { SetMonoid(setOf(it)) })
      val counts = nested.runFold(multisets, Forget { MultisetMonoid(mapOf(it to 2)) })
      val input = listOf(listKOf(3, 1), listKOf(), listKOf(2, 3))

      elements.run(input).value.toList() shouldBe listOf(3, 1, 2)
      counts.run(input).counts.toList() shouldBe listOf(3 to 4, 1 to 2, 2 to 2)
      elements.run(emptyList()) shouldBe sets.empty
      counts.run(listOf(listKOf())) shouldBe multisets.empty
    }

    it("throws when a combined multiplicity overflows") {
      shouldThrow<ArithmeticException> {
        each.foldMapOf(multisets, { MultisetMonoid(mapOf(1 to it)) }, listKOf(Int.MAX_VALUE, 1))
      }
    }

    it("hashes distinct singleton keys only a bounded number of times per key") {
      val keys = List(256) { CountingKey(it) }
      val input = ListK(keys)
      val traversal = Traversal.listK<CountingKey, CountingKey>()

      traversal.foldMapOf(setDictionary(), { SetMonoid(setOf(it)) }, input).value.size shouldBe keys.size
      traversal.foldMapOf(multisetDictionary(), { MultisetMonoid(mapOf(it to 1)) }, input).counts.size shouldBe keys.size
      keys.sumOf { it.hashes } shouldBeLessThan 20 * keys.size
    }

    it("uses the supplied combine function for custom collection dictionaries") {
      val reverse = MonoidOf(SetMonoid<Int>()) { a, b -> SetMonoid(b.value union a.value) }
      val first = MonoidOf(MultisetMonoid<Int>()) { a, _ -> a }
      val input = listKOf(1, 2)

      each.foldMapOf(reverse, { SetMonoid(setOf(it)) }, input).value.toList() shouldBe listOf(2, 1)
      each.foldMapOf(first, { MultisetMonoid(mapOf(it to 1)) }, input).counts shouldBe mapOf(1 to 1)
    }
  }
})

@Suppress("UNCHECKED_CAST")
private fun <A> setDictionary() = MonoidOf.from(SetMonoid::class.java as Class<SetMonoid<A>>)

@Suppress("UNCHECKED_CAST")
private fun <A> multisetDictionary() = MonoidOf.from(MultisetMonoid::class.java as Class<MultisetMonoid<A>>)

private class CountingKey(private val id: Int) {
  var hashes = 0

  override fun hashCode(): Int {
    hashes++
    return id
  }
}
