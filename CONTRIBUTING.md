# Contributing to Kotlinz

## Development setup

Fork the repository, clone your fork, and create a branch from `master`.
Install JDK 17 and point `JAVA_HOME` to it. Use the checked-in Gradle wrapper
so you run the same Gradle version as CI.

```sh
./gradlew build
```

This compiles the library, runs the Kotest suite, and checks lint and
formatting. CI runs `./gradlew build publishToMavenLocal` on pull requests,
`master`, and version tags to exercise the same Maven publication step as
JitPack. A separate Gradle consumer resolves the published runtime and KSP
classifier from the local Maven repository and checks their contents.
For version tags, CI also checks that the tag is valid SemVer and
matches the generated Maven POM version.
The tag build also lists changes since the previous version tag in its job summary.
Kotlin compiler warnings in the library, lens processor, Maven consumer, and
lens processor consumer tests (including generated code) fail the build.
Library tests also treat warnings as errors, except for unchecked casts
(`UNCHECKED_CAST`). These remain visible as warnings throughout the library test suite.
Library code is under `src/main/kotlin`, with tests under `src/test/kotlin`.

Run `./gradlew lintKotlin` to check Kotlin sources and Gradle Kotlin scripts with
ktlint. It rejects unused and wildcard imports, requires braces around multiline
loop bodies, and requires parentheses when mixing `&&` and `||`, as in
`a || (b && c)`. If one branch of an `if` expression uses braces, all branches
must use them. ktlint also rejects redundant labeled returns at the end of a
lambda while allowing early returns. Omit the redundant `: Unit` return type
on functions with block bodies. Omit empty parentheses before a trailing lambda
when it is the only argument, as in `items.map { it.id }`. Follow Kotlin's
modifier order, as in `private inline fun` and `final override suspend fun`.
The build runs the same lint check.

Run `./gradlew spotlessApply` to remove trailing whitespace and normalize Kotlin
source and Gradle Kotlin script endings to a single newline. Run
`./gradlew spotlessCheck` to check formatting locally. The build runs the same
check through Gradle's `check` task. Both ktlint and Spotless include the Kotlin
files in the Maven consumer project under `.github/tests/maven-consumer`.

Run `ruby .github/tests/ci_action_pins_test.rb` to check that external GitHub
Actions use full commit SHAs. CI runs the same check.
Run `ruby .github/tests/ci_release_version_test.rb` with Python 3 installed to
test the release version check locally.
Run `ruby .github/tests/ci_release_notes_test.rb` with Python 3 installed and
from a clone with full history and tags to test release notes generation locally.

## Documentation checks

The [guides](docs/README.md) are built with VitePress. Use a Node.js LTS release
with npm to check the VitePress configuration and link plugin, build the site,
and preview changes locally.

```sh
npm ci
npm run docs:lint
npm run docs:format:check
npm run docs:typecheck
npm run docs:build
npm run docs:dev
```

Run `npm run docs:lint` to check the VitePress TypeScript files with Oxlint.
Warnings fail the check. Oxlint also rejects explicit `any` types, non-null assertions,
and `@ts-ignore` comments.
Run `npm run docs:format` to apply Prettier fixes to the same files.

To check generated API documentation, run `./gradlew dokkaGeneratePublicationHtml`.
The output is in `build/dokka/html`. If you change the Pages workflow, run
`ruby .github/tests/docs_permissions_test.rb` with Ruby installed.

## Open a pull request

- Keep the change focused and update the relevant tests or guides when behavior changes.
- Use a [Conventional Commit](https://www.conventionalcommits.org/) subject for the pull request title.
- Open the pull request from your fork against `kotlinz/kotlinz:master`. Describe the change, why it is needed, and which checks you ran.
