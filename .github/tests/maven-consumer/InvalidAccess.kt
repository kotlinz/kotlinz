import com.github.kotlinz.kotlinz.data.function.Function1
import com.github.kotlinz.kotlinz.data.identity.Identity

fun invalidAccess() {
    mapped.f("wrong type")
    mapped.fb
    density.f(Identity<Any?>("wrong type"))
    density.fb
    Function1.narrow(composed.outer)("wrong type")
    composed.inner
}
