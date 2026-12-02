package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadRec

/** Monad instance for [ListT]; lawful for any base monad because effects are interleaved per element. */
interface ListTMonad<F> : Monad<K1<ListT.T, F>>, ListTApplicative<F>, ListTFunctor<F> {
    override fun <A> join(v: K1<K1<ListT.T, F>, K1<K1<ListT.T, F>, A>>): ListT<F, A> = bind({ it }, v)

    override fun <A, B> bind(f: (A) -> K1<K1<ListT.T, F>, B>, v: K1<K1<ListT.T, F>, A>): ListT<F, B> {
        val base = monad
        val source = ListT.narrow(v)
        return if (base is MonadRec<F>) bindRec(base, f, source) else ListT(base) {
            base.bind({ step: ListTStep<F, A> ->
                when (step) {
                    is Maybe.Just -> (ListT.narrow(f(step.value.first)) concat bind(f, step.value.second)).run
                    is Maybe.None -> base.pure(Maybe.None())
                }
            }, source.run)
        }
    }

    private fun <A, B> bindRec(
        base: MonadRec<F>, f: (A) -> K1<K1<ListT.T, F>, B>, source: ListT<F, A>
    ): ListT<F, B> = ListT(base) {
        val first = source.run
        base.tailRecM(ListT(base) { first }) { stream ->
            base.bind({ step: ListTStep<F, A> -> bindStep(base, f, step) }, stream.run)
        }
    }

    private fun <A, B> bindStep(
        base: MonadRec<F>, f: (A) -> K1<K1<ListT.T, F>, B>, step: ListTStep<F, A>
    ): K1<F, Either<ListT<F, A>, ListTStep<F, B>>> = when (step) {
        is Maybe.None -> base.pure(Either.Right(Maybe.None()))
        is Maybe.Just -> {
            val (head, tail) = step.value
            val branch = ListT.narrow(f(head))
            branch.monad.fmap({ branchStep: ListTStep<F, B> ->
                when (branchStep) {
                    is Maybe.None -> Either.Left(tail)
                    is Maybe.Just -> {
                        val (value, rest) = branchStep.value
                        Either.Right(Maybe.Just(value to (rest concat bindRec(base, f, tail))))
                    }
                }
            }, branch.run)
        }
    }
}
