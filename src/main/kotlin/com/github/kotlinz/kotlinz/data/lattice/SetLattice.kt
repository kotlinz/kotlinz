package com.github.kotlinz.kotlinz.data.lattice

import com.github.kotlinz.kotlinz.data.structuralSnapshot
import com.github.kotlinz.kotlinz.type.lattice.Lattice

/**
 * Lattice of sets: join is union and meet is intersection. Not bounded, as there is no universal top set.
 *
 * [value] is an unmodifiable snapshot. All operations use structural equality (`equals` and `hashCode`).
 * Construction and [copy] throw [IllegalArgumentException] if distinct input elements are structurally equal.
 *
 * ```kotlin
 * val clazz = SetLattice::class.java as Class<SetLattice<Int>>
 * JoinSemilattice.join(clazz, setOf(1, 2).toLattice(), setOf(2, 3).toLattice()) // SetLattice({1, 2, 3})
 * MeetSemilattice.meet(clazz, setOf(1, 2).toLattice(), setOf(2, 3).toLattice()) // SetLattice({2})
 * ```
 */
class SetLattice<A>(value: Set<A>) : Lattice<Set<A>, SetLattice<A>> {
    val value: Set<A> = value.structuralSnapshot()

    /** Creates the empty set; required by reflective lookups such as `JoinSemilattice.join(type, a, b)`. */
    constructor(): this(setOf())

    fun copy(value: Set<A> = this.value): SetLattice<A> = SetLattice(value)

    operator fun component1(): Set<A> = value

    override fun join(a: SetLattice<A>, b: SetLattice<A>) = (a.value union b.value).toLattice()
    override fun meet(a: SetLattice<A>, b: SetLattice<A>) = (a.value intersect b.value).toLattice()

    override fun equals(other: Any?): Boolean = other is SetLattice<*> && value == other.value
    override fun hashCode(): Int = value.hashCode()
    override fun toString(): String = "SetLattice(value=$value)"
}

/** Wraps this set in a [SetLattice]. */
fun <A> Set<A>.toLattice() = SetLattice(this)
