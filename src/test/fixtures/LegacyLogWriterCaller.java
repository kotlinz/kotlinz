package com.github.kotlinz.kotlinz;

import com.github.kotlinz.kotlinz.data.identity.Identity;
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid;
import com.github.kotlinz.kotlinz.data.rws.RWSMonadWriter;
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadWriter;

// Compile with javac --release 17 against Kotlinz commit 29c2a85c and kotlin-stdlib.
// Store the resulting class as LegacyLogWriterCaller.class.bin in src/test/resources under the same package.
public final class LegacyLogWriterCaller {
    public static Object runRws(RWSMonadWriter<Integer, StringMonoid, Integer> writer) {
        return writer.tell(new StringMonoid("log")).getRun().invoke(3, 5);
    }

    public static Object runRwst(RWSTMonadWriter<Identity.T, Integer, StringMonoid, Integer> writer) {
        return writer.tell(new StringMonoid("log")).getRun().invoke(3, 5);
    }
}
