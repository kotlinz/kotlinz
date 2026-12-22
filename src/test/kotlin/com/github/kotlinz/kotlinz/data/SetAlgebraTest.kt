package com.github.kotlinz.kotlinz.data

import com.github.kotlinz.kotlinz.data.lattice.SetLattice
import com.github.kotlinz.kotlinz.data.lattice.toLattice
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.toSetMonoid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.Collections
import java.util.IdentityHashMap

class SetAlgebraTest : DescribeSpec({
    describe("Structural set equality") {
        it("should reject identity sets with structurally equal elements") {
            val source = identitySet(Key(1), Key(1))
            source.size shouldBe 2

            shouldThrow<IllegalArgumentException> { SetMonoid(source) }
            shouldThrow<IllegalArgumentException> { SetLattice(source) }
            shouldThrow<IllegalArgumentException> { SetMonoid<Key>().copy(value = source) }
            shouldThrow<IllegalArgumentException> { SetLattice<Key>().copy(value = source) }
        }

        it("should protect copied values from later mutations") {
            val source = identitySet(Key(1))
            val (monoid) = SetMonoid<Key>().copy(value = source)
            val (lattice) = SetLattice<Key>().copy(value = source)
            source.add(Key(1))

            monoid shouldBe setOf(Key(1))
            lattice shouldBe setOf(Key(1))
            shouldThrow<UnsupportedOperationException> { (monoid as MutableSet<Key>).clear() }
            shouldThrow<UnsupportedOperationException> { (lattice as MutableSet<Key>).clear() }
        }

        it("should use structural membership across ordinary and identity sets") {
            val ordinary = setOf(Key(1), Key(2))
            val source = identitySet(Key(2), Key(3))
            val a = ordinary.toSetMonoid()
            val b = source.toSetMonoid()
            val x = ordinary.toLattice()
            val y = source.toLattice()

            b.op(b, b.mzero()) shouldBe b
            b.op(b.mzero(), b) shouldBe b
            y.join(y, y) shouldBe y
            y.meet(y, y) shouldBe y
            a.op(a, b).value shouldBe setOf(Key(1), Key(2), Key(3))
            x.join(x, y).value shouldBe setOf(Key(1), Key(2), Key(3))
            x.meet(x, y).value shouldBe setOf(Key(2))
            a.monus(a, b).value shouldBe setOf(Key(1))
        }
    }
})

private data class Key(val id: Int)

private fun identitySet(vararg keys: Key) =
    Collections.newSetFromMap(IdentityHashMap<Key, Boolean>()).apply { addAll(keys) }
