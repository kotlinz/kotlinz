package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.listt.BranchingMonadRec
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.StateMonadRec
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class LogicTMonadRecTest : DescribeSpec({
    describe("LogicT observation over MonadRec") {
        it("should collect all 100,000 State results in order") {
            val base = object : StateMonadRec<Unit> {}
            val values = (0 until 100_000).toList()
            val search = LogicT.fromList(base, values)

            State.narrow(search.observeAllT()).run(Unit) shouldBe (values to Unit)
        }

        it("should collect 100,000 State results without evaluating the deferred tail") {
            val base = object : StateMonadRec<Unit> {}
            val values = (0 until 100_000).toList()
            val search = LogicT.fromList(base, values) orElse LogicT.defer(base) {
                error("The deferred tail was evaluated")
            }

            State.narrow(search.observeManyT(values.size)).run(Unit) shouldBe (values to Unit)
        }

        it("should thread State effects in order on every run") {
            val base = object : StateMonadRec<Int> {}
            val increment = LogicT.lift(base, State<Int, Int> { state -> state to state + 1 })
            val search = increment orElse increment
            val all = State.narrow(search.observeAllT())
            val bounded = State.narrow(search.observeManyT(1))

            all.run(10) shouldBe (listOf(10, 11) to 12)
            all.run(20) shouldBe (listOf(20, 21) to 22)
            bounded.run(10) shouldBe (listOf(10) to 11)
        }

        it("should collect independent result lists for each base branch") {
            val base = BranchingMonadRec
            val search = LogicT.pure(base, 1) orElse LogicT.lift(base, listKOf(2, 3)) orElse LogicT.pure(base, 4)

            ListK.narrow(search.observeAllT()) shouldBe listKOf(listOf(1, 2, 4), listOf(1, 3, 4))
            ListK.narrow(search.observeManyT(2)) shouldBe listKOf(listOf(1, 2), listOf(1, 3))
        }
    }
})
