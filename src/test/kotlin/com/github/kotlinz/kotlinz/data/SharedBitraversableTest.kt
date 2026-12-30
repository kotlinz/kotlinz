package com.github.kotlinz.kotlinz.data

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.data.validated.Validated
import com.github.kotlinz.kotlinz.type.Bifoldable
import com.github.kotlinz.kotlinz.type.Bifunctor
import com.github.kotlinz.kotlinz.type.Bitraversable
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.lang.reflect.Modifier

class SharedBitraversableTest : DescribeSpec({
    describe("binary type class instances") {
        listOf(Either::class.java, Ior::class.java, Validated::class.java, Tuple2::class.java).forEach { type ->
            it("should store a single shared Bitraversable for ${type.simpleName}") {
                val dictionary = type.declaredFields.single {
                    Bifunctor::class.java.isAssignableFrom(it.type) || Bifoldable::class.java.isAssignableFrom(it.type)
                }

                Modifier.isStatic(dictionary.modifiers) shouldBe true
                Bitraversable::class.java.isAssignableFrom(dictionary.type) shouldBe true
            }
        }
    }
})
