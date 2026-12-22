# Getting started

Kotlinz is a typed functional programming library for Kotlin/JVM. It requires only the Kotlin standard
library at runtime. This page shows how to add it to your build and walks through a first example.

## Installation

The walkthrough uses APIs from the current source, including `State.fx` and `ListK`, which are absent
from the `0.3.0` tag. [Build from source](#build-from-source) to follow the full walkthrough.

To install a tagged version through [JitPack](https://jitpack.io/#kotlinz/kotlinz), replace `$version`
in the dependency coordinates with the tag you want to use.

::: code-group

<!-- nocheck -->
```kotlin [Gradle (Kotlin DSL)]
repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    implementation("com.github.kotlinz:kotlinz:$version")
}
```

```groovy [Gradle (Groovy DSL)]
repositories {
    mavenCentral()
    maven { url "https://jitpack.io" }
}

dependencies {
    implementation "com.github.kotlinz:kotlinz:$version"
}
```

```xml [Maven]
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.kotlinz</groupId>
    <artifactId>kotlinz</artifactId>
    <version>$version</version>
</dependency>
```

:::

### Build from source

With JDK 17 installed, run this command from a checkout of the current source:

```sh
./gradlew build
```

The build runs the checks and writes the library JAR to `build/libs/`. Copy the JAR without the
`-sources` suffix to `libs/kotlinz.jar` in your Kotlin/JVM project. Add it to your project's
`build.gradle.kts` alongside the Kotlin JVM plugin:

<!-- nocheck -->
```kotlin
dependencies {
    implementation(files("libs/kotlinz.jar"))
}
```

The file dependency adds only the Kotlinz JAR. The
[Kotlin/JVM Gradle plugin](https://kotlinlang.org/docs/gradle-configure-project.html#dependency-on-the-standard-library)
in the consuming project adds the standard library (`kotlin-stdlib`) by default. If you disable that
default, declare `implementation(kotlin("stdlib"))` in the consuming project's dependencies.

The current source targets JVM 17.

## A first example

Data types expose their most common operations as (mostly `infix`) members and companion functions, so you can
use them without touching type classes at all:

```kotlin
import com.github.kotlinz.kotlinz.data.maybe.Maybe

fun parse(s: String): Maybe<Int> = s.toIntOrNull()?.let { Maybe.Just(it) } ?: Maybe.None()

val doubled = parse("21") fmap { it * 2 }
val sum = Maybe.liftA2 { a: Int, b: Int -> a + b }(parse("1"), parse("2"))
val chained = parse("8") bind { n -> if (n > 0) Maybe.Just(100 / n) else Maybe.None() }

check(doubled == Maybe.Just(42))
check(sum == Maybe.Just(3))
check(chained == Maybe.Just(12))
check(parse("x").getOrElse(0) == 0)
```

## Do-notation with `fx`

Chains of `bind` read better as a comprehension. `fx` is available on the companions of most monads:

```kotlin
import com.github.kotlinz.kotlinz.data.state.State

val nextId = State.fx<Int, String> {
  val id = State.get<Int>().bind()
  State.put(id + 1).bind()
  "user-$id"
}

check(nextId.run(7) == Pair("user-7", 8))
```

See [Monad comprehension](fx.md) for multi-shot monads and caveats.

## Writing generic code

Generic code takes a type-class instance and works on `K1<F, A>`. Here, `MaybeFunctor` and `ListKFunctor`
provide default implementations, so anonymous objects supply the instances. Use `narrow` to recover the
concrete result:

```kotlin
import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKFunctor
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeFunctor
import com.github.kotlinz.kotlinz.type.Functor

fun <F> describe(functor: Functor<F>, v: K1<F, Int>): K1<F, String> = functor.fmap({ "#$it" }, v)

check(Maybe.narrow(describe(object : MaybeFunctor {}, Maybe.Just(1))) == Maybe.Just("#1"))
check(ListK.narrow(describe(object : ListKFunctor {}, listKOf(1, 2))) == listKOf("#1", "#2"))
```

For dictionary-backed instances, call a constructor such as `ValidatedApplicativeOf(errors)` or a companion
factory such as `Writer.instance(logs)`. See the [instance examples](hkt.md#instance-interfaces-vs-companion-and-member-helpers).

## FAQ and troubleshooting

### Why is `State.fx` unresolved after installation?

The `0.3.0` tag predates `State.fx`. Follow the [source installation steps](#build-from-source)
to use it in your project.

### How do I call `Maybe` methods on a `K1<Maybe.T, A>` result?

Generic type-class methods return the higher-kinded representation. Use `Maybe.narrow(result)` to recover
the concrete `Maybe<A>` when the value came from the `Maybe` instance. See
[`narrow`: getting the concrete type back](hkt.md#narrow-getting-the-concrete-type-back).

### Why does the compiler reject a suspend call inside `fx`?

`MonadScope` restricts suspension to operations in its scope, such as `.bind()`. Call unrelated suspend
functions such as `delay` from the surrounding suspend function. See the
[monad comprehension caveats](fx.md#caveats).

## Next steps

- [Higher-kinded types and conventions](hkt.md) explains the `K1` encoding that everything else builds on.
- [Type classes](type-classes/README.md) covers the hierarchy and which data type implements which class.
- [Data types](data-types.md) tours `Maybe`, `Either`, `Validated`, `IO`, `State` and friends;
  [Data structures](data-structures.md), [Effects](effects.md) and [Optics](optics.md) cover the rest.
- The [guides overview](README.md) lists every guide in a suggested reading order.
