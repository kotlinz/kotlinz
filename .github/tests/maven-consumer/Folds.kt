import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.coyoneda.Coyoneda
import com.github.kotlinz.kotlinz.data.density.Density
import com.github.kotlinz.kotlinz.data.function.Function1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.procompose.Procompose

val mapped = Coyoneda.of(Identity(1)) { n: Int -> n + 1 }
val density = Density.of({ fb: K1<Identity.T, Int> -> Identity.narrow(fb).value * 3 }, Identity(2))
val composed = Procompose.of(Function1 { n: Int -> n * 2 }, Function1 { s: String -> s.length })

fun main() {
    check(mapped.fold(object : Coyoneda.Fold<Identity.T, Int, Int> {
        override fun <B> invoke(fb: K1<Identity.T, B>, f: (B) -> Int) = f(Identity.narrow(fb).value)
    }) == 2)

    check(density.fold(object : Density.Fold<Identity.T, Int, Int> {
        override fun <B> invoke(f: (K1<Identity.T, B>) -> Int, fb: K1<Identity.T, B>) = f(fb)
    }) == 6)

    check(composed.fold(object : Procompose.Fold<Function1.T, Unit, Function1.T, Unit, String, Int, Int> {
        override fun <B> invoke(outer: K3<Function1.T, Unit, B, Int>, inner: K3<Function1.T, Unit, String, B>) =
            Function1.narrow(outer)(Function1.narrow(inner)("abcd"))
    }) == 8)
}
