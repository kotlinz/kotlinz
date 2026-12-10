package com.github.kotlinz.kotlinz.data.writer;

import com.github.kotlinz.kotlinz.K1;
import com.github.kotlinz.kotlinz.data.writert.WriterT;
import com.github.kotlinz.kotlinz.type.monad.Monad;
import kotlin.Pair;

public final class JavaWriterConstructors {
    public static <W, A> Writer<W, A> writer(Class<W> type, Pair<A, W> run) {
        return new Writer<>(type, run);
    }

    public static <F, W, A> WriterT<F, W, A> writerT(
            Monad<F> monad, Class<W> type, K1<F, Pair<A, W>> run) {
        return new WriterT<>(monad, type, run);
    }

    private JavaWriterConstructors() {}
}
