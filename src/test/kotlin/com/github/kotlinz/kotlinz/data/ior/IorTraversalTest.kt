package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IorTraversalTest : DescribeSpec({
  val lists = object : IorMonad<ListMonoid> {
    override val type = ListMonoid::class.java
  }
  val strings = object : IorMonadOf<StringMonoid> {
    override val semigroup = SemigroupOf.from(StringMonoid::class.java)
  }

  describe("Ior traversal") {
    val input = (0 until 100_000).toList()

    it("collects class-backed singleton warnings and ListK values in input order") {
      val result = Ior.narrow(ListK(input).traverse(lists) { n ->
        Ior.both(ListMonoid(listOf(n)), n + 1)
      })

      result shouldBe Ior.Both(ListMonoid(input), ListK(input.map { it + 1 }))
    }

    it("collects dictionary-backed string warnings across Right and Both in a Chain") {
      val result = Ior.narrow(Chain.fromList(input).traverse(strings) { n ->
        if (n % 2 == 0) Ior.right(n) else Ior.both(StringMonoid("$n,"), n)
      })

      result as Ior.Both
      result.left.value shouldBe input.filter { it % 2 != 0 }.joinToString("") { "$it," }
      Chain.narrow(result.right).toList() shouldBe input
    }

    it("keeps warnings through the first Left and evaluates every callback right to left") {
      val numbers = (1..5).toList()
      listOf(1, 3, 5).forEach { failure ->
        val calls = mutableListOf<Int>()
        val result = Ior.narrow(Chain.fromList(numbers).traverse(strings) { n ->
          calls.add(n)
          if (n == failure || n == 5) Ior.left<StringMonoid, Int>(StringMonoid("!$n"))
          else Ior.both(StringMonoid("$n"), n)
        })

        calls shouldBe numbers.asReversed()
        (result as Ior.Left).value shouldBe StringMonoid((1 until failure).joinToString("") + "!$failure")
      }
    }

    it("preserves Right when there are no warnings") {
      listOf(emptyList(), listOf(1, 2)).forEach { numbers ->
        Ior.narrow(ListK(numbers).traverse(lists) { Ior.right(it) }) shouldBe Ior.Right<ListMonoid, ListK<Int>>(ListK(numbers))
      }
    }

    it("copies a shared list when warnings combine, leaving a single warning live until then") {
      val buffer = mutableListOf<Int>()
      val result = Ior.narrow(ListK(listOf(1, 2, 3)).traverse(lists) { n ->
        buffer.clear()
        buffer.add(n)
        Ior.both(ListMonoid(buffer), n)
      })

      (result as Ior.Both).left.value shouldBe listOf(1, 2, 2)
    }

    it("uses custom semigroup operations even for built-in warning types") {
      val reverse = object : IorMonadOf<StringMonoid> {
        override val semigroup = SemigroupOf<StringMonoid> { a, b -> StringMonoid(b.value + a.value) }
      }
      val result = Ior.narrow(chainOf(1, 2, 3).traverse(reverse) { Ior.both(StringMonoid("$it"), it) })

      (result as Ior.Both).left shouldBe StringMonoid("321")
    }

    it("honors overrides of prependLeft") {
      val custom = object : IorMonad<StringMonoid> {
        override val type = StringMonoid::class.java
        override fun <A> prependLeft(s: StringMonoid, v: Ior<StringMonoid, A>): Ior<StringMonoid, A> =
          super.prependLeft(StringMonoid("[${s.value}]"), v)
      }
      val result = Ior.narrow(chainOf(1, 2).traverse(custom) { Ior.both(StringMonoid("$it"), it) })

      (result as Ior.Both).left shouldBe StringMonoid("[1][2]")
    }
  }
})
