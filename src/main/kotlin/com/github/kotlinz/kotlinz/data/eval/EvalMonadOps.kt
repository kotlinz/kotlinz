package com.github.kotlinz.kotlinz.data.eval

import com.github.kotlinz.kotlinz.type.monad.MonadOps

/** Monad lifting helpers for [Eval]. */
interface EvalMonadOps: MonadOps<Eval.T>, EvalMonad
