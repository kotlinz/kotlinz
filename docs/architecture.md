# Architecture for contributors

The library source is under `src/main/kotlin/com/github/kotlinz/kotlinz/`. The tests mirror that
package layout under `src/test/kotlin/com/github/kotlinz/kotlinz/`.

## How the library fits together

| Source path | What it contains |
| --- | --- |
| `Kinds.kt` | The `K1` and related interfaces used to represent type constructors in Kotlin. |
| `type/` | Generic type classes, such as `Functor` and `Monad`, whose operations use those interfaces. |
| `data/` | Concrete data types and their type-class instance interfaces, grouped by data type. This also includes effects and monad transformers. |
| `syntax/` | The coroutine-based implementation of monad comprehensions, including the replay used by multi-shot monads. |
| `optics/` | Lenses, prisms, traversals and other optics built on the profunctor interfaces in `type/profunctor/`. |

## Lens generation

The root library defines `@GenerateLenses` and the `Lens` API in `optics/`.
The `lens-processor` subproject runs at compile time through Kotlin Symbol Processing (KSP).
Start with `LensProcessorProvider.kt` under `lens-processor/src/main/kotlin/`, which finds annotated
data classes and generates Kotlin objects that use the library's `Lens` API. The root Gradle build
publishes the processor JAR under the `lens-processor` classifier.

The `lens-processor-test` subproject applies the processor to its test sources and uses the root
library as a test dependency. Start with `GeneratedLensTest.kt` to see a generated field lens compose
with a traversal and update nested values. See [Generate field lenses with KSP](optics.md#generate-field-lenses-with-ksp)
for consumer setup and supported models.

## Trace a concrete operation

Start with `data/maybe/Maybe.kt`. The `Maybe<A>` type implements `K1<Maybe.T, A>`, so generic
operations can refer to its type constructor through the witness `Maybe.T`. Its member `fmap`
delegates to a `MaybeMonad` instance, which inherits the implementation from `MaybeFunctor`.
In `data/maybe/MaybeFunctor.kt`, that implementation narrows the generic value with `Maybe.narrow`
and applies the function only in the `Just` case. The generic contract lives in `type/Functor.kt`.

For behavior tests, start with `data/maybe/MaybeTest.kt` in the test tree. For reusable type-class
law checks, look in the test tree's `law/` package. For example, `FunctorLaw.kt` checks identity
and composition for a supplied functor.

See [Higher-kinded types and conventions](hkt.md) for the encoding and instance conventions,
[Monad comprehension](fx.md) for the coroutine behavior, and [Optics](optics.md) for the profunctor
encoding.
