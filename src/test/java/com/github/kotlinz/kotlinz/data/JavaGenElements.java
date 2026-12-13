package com.github.kotlinz.kotlinz.data;

import com.github.kotlinz.kotlinz.data.gen.Gen;

import java.util.List;

public final class JavaGenElements {
    public static List<String> sampleBeforeAndAfterArrayMutation() {
        String[] values = {"before"};
        Gen<String> generator = Gen.Companion.elements(values);
        String firstSample = generator.sample(42L);
        values[0] = "after";
        return List.of(firstSample, generator.sample(42L));
    }

    private JavaGenElements() {}
}
