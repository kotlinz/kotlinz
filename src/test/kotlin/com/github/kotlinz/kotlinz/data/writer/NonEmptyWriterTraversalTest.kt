package com.github.kotlinz.kotlinz.data.writer

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.nonemptymap.NonEmptyMap
import com.github.kotlinz.kotlinz.data.nonemptymap.nonEmptyMapOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyWriterTraversalTest : DescribeSpec({
  val lists = MonoidOf.from(ListMonoid::class.java)
  val strings = object : WriterMonad<StringMonoid> {
    override val type = StringMonoid::class.java
  }

  describe("Non-empty Writer traversals") {
    val input = (0 until 100_000).toList()
    val list = NonEmptyList(0, input.drop(1))
    val map = requireNotNull(NonEmptyMap.fromMap(input.associateBy { -it }))

    it("traverses a list right to left with dictionary logs in list order") {
      val calls = mutableListOf<Int>()
      val result = Writer.narrow(list.traverse(Writer.instance(lists)) { n ->
        calls.add(n)
        Writer.writer(lists, n + 1 to ListMonoid(listOf(n)))
      })

      calls shouldBe input.asReversed()
      NonEmptyList.narrow(result.run.first).toList() shouldBe input.map { it + 1 }
      result.run.second.value shouldBe input
      result.logMonoid shouldBe lists
    }

    it("traverses map values and collects class-backed logs in insertion order") {
      val calls = mutableListOf<Int>()
      val result = Writer.narrow(map.traverse(strings) { n ->
        calls.add(n)
        Writer(strings.type, n + 1 to StringMonoid("$n,"))
      })

      calls shouldBe input
      NonEmptyMap.narrow(result.run.first).toMap().toList() shouldBe input.map { -it to it + 1 }
      result.run.second.value shouldBe input.joinToString("") { "$it," }
      result.type shouldBe strings.type
    }

    it("collects class-backed string logs in list order with traverse1") {
      val result = Writer.narrow(list.traverse1(strings) { n -> Writer(strings.type, -n to StringMonoid("$n,")) })

      NonEmptyList.narrow(result.run.first).toList() shouldBe input.map { -it }
      result.run.second.value shouldBe input.joinToString("") { "$it," }
      result.type shouldBe strings.type
    }

    it("collects dictionary list logs in map order with traverse1") {
      val result = Writer.narrow(map.traverse1(Writer.instance(lists)) { n -> Writer.writer(lists, -n to ListMonoid(listOf(n))) })

      NonEmptyMap.narrow(result.run.first).toMap().toList() shouldBe input.map { -it to -it }
      result.run.second.value shouldBe input
      result.logMonoid shouldBe lists
    }

    it("keeps the callback writer's dictionary for singleton inputs") {
      val log = MonoidOf.from(StringMonoid::class.java)
      val single = Writer.writer(log, 2 to StringMonoid("one"))
      val xs = Writer.narrow(nonEmptyListOf(1).traverse1(strings) { single })
      val ys = Writer.narrow(nonEmptyMapOf("a" to 1).traverse(strings) { single })

      xs.run shouldBe (nonEmptyListOf(2) to single.run.second)
      ys.run shouldBe (nonEmptyMapOf("a" to 2) to single.run.second)
      xs.logMonoid shouldBe log
      ys.logMonoid shouldBe log
    }

    it("snapshots a reused buffer before each subsequent callback") {
      val classLists = object : WriterMonad<ListMonoid> {
        override val type = ListMonoid::class.java
      }
      val buffer = mutableListOf<Int>()
      fun write(n: Int): Writer<ListMonoid, Int> {
        buffer.clear()
        buffer.addAll(listOf(n, -n))
        return Writer.writer(lists, n to ListMonoid(buffer))
      }
      val xs = Writer.narrow(nonEmptyListOf(1, 2, 3).traverse1(Writer.instance(lists), ::write))
      val ys = Writer.narrow(nonEmptyMapOf(3 to 1, 2 to 2, 1 to 3).traverse(classLists, ::write))
      buffer.clear()

      xs.run.second.value shouldBe listOf(1, -1, 2, -2, 3, -3)
      ys.run.second.value shouldBe xs.run.second.value
      ys.type shouldBe classLists.type
    }

    it("honors custom ap in both fold directions") {
      val custom = object : WriterMonad<StringMonoid> {
        override val type = strings.type
        override fun <A, B> ap(f: K1<K1<Writer.T, StringMonoid>, (A) -> B>, v: K1<K1<Writer.T, StringMonoid>, A>): Writer<StringMonoid, B> =
          super.ap(f, v).mapRun { (value, log) -> value to StringMonoid("[${log.value}]") }
      }
      fun write(n: Int) = Writer(strings.type, n to StringMonoid("$n"))
      val xs = Writer.narrow(nonEmptyListOf(1, 2, 3).traverse(custom, ::write))
      val ys = Writer.narrow(nonEmptyMapOf(3 to 1, 2 to 2, 1 to 3).traverse1(custom, ::write))

      xs.run.second shouldBe StringMonoid("[1[23]]")
      ys.run.second shouldBe StringMonoid("[[12]3]")
    }
  }
})
