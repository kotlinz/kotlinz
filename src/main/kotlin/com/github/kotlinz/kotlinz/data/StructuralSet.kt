package com.github.kotlinz.kotlinz.data

import java.util.Collections

internal fun <A> Set<A>.structuralSnapshot(): Set<A> {
    val snapshot = LinkedHashSet(this)
    require(snapshot.size == size) { "Set contains distinct elements that are structurally equal" }
    return Collections.unmodifiableSet(snapshot)
}
