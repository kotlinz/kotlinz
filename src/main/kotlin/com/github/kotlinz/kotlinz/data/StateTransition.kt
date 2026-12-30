package com.github.kotlinz.kotlinz.data

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad

internal fun <F, I, J, K, A, B> Monad<F>.sequenceState(
    first: (I) -> K1<F, Pair<A, J>>,
    next: (A) -> (J) -> K1<F, Pair<B, K>>,
): (I) -> K1<F, Pair<B, K>> = { initial ->
    bind({ (value, state) -> next(value)(state) }, first(initial))
}
