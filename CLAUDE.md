# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

An IntelliJ IDEA plugin (`dev.jeka.ide`, published as "JeKa" on the JetBrains Marketplace) that integrates the [JeKa build tool](https://jeka.dev). Built with the IntelliJ Platform Gradle Plugin 2.x, targeting IntelliJ IDEA 2026.3 (`sinceBuild = 263`). Lombok is used throughout.

The 2026.3 platform is compiled for Java 25, so the build uses a Java 25 Gradle toolchain. The Gradle daemon itself can run on an older JDK. Since 2025.3 IntelliJ ships as a single product, so use `IntelliJPlatformType.IntellijIdea`: there is no Community edition to target. The `intellijIdea(...)` dependency takes the build number (`263.8311.100`), because the marketing version `2026.3.1` doesn't resolve.

## Git workflow

Work directly on the local `main` branch. Do not create feature branches, push, or open PRs unless explicitly asked.

The user checks changes by hand by launching the sandbox IDE from IntelliJ with the `jeka-ide-ij [runIde]` Gradle run configuration (`.idea/runConfigurations/jeka_ide_ij__runIde_.xml`). It builds and runs whatever is in the working tree of `main`, so:

- Keep `main` compiling (`./gradlew compileJava`) after every step, so the sandbox IDE can always be launched.
- Make intermediate commits on `main` at each coherent, compiling step of a multi-step change, so each step can be checked or reverted on its own. Never commit code that doesn't compile.
- Don't launch `runIde` yourself, since it opens a GUI IDE for the user to try out. After a change, say what to check in the sandbox IDE.

## Commands

```bash
./gradlew buildPlugin          # build the distributable plugin zip (build/distributions)
./gradlew runIde               # launch a sandbox IDE with the plugin installed
./gradlew test                 # run all tests (JUnit 5)
./gradlew test --tests 'dev.jeka.ide.intellij.extension.action.SyncAllActionTest'   # single test class
./gradlew verifyPlugin         # run the JetBrains plugin verifier against the IDEs configured in build.gradle.kts
```

Plugin version is `pluginVersion` in `gradle.properties` (format `YYMM.x.y`).

**Build dependency caveat:** `jeka-core` is consumed as a local jar
(`/Users/jerome/IdeaProjects/jeka/core/jeka-output/distrib/bin/dev.jeka.jeka-core.jar`), not from Maven Central. The build fails if the sibling `jeka` repo hasn't been built. The Maven coordinate alternative is commented out in `build.gradle.kts`.

## Architecture

All extension points are registered in `src/main/resources/META-INF/plugin.xml`. Start there to find where a feature comes from.

The plugin does not model JeKa projects itself. It **shells out to the `jeka` CLI** and lets JeKa generate the `.iml` files:

- `engine/JekaCommandRunner` is the core. "Sync" runs `jeka intellij: sync` in a background `Task.Backgroundable`, then `refreshAfterIml` registers the generated `.iml` in `.idea/modules.xml` and forces VFS refreshes (including deliberate touch/retry loops on `modules.xml` so IntelliJ notices the new module). If the first sync fails, it retries once with `--force -cw`. Scaffolding (`jeka ... scaffold`) is chained to a sync the same way.
- `common/CmdHelper` builds the command line. It prefers a `jeka`/`jeka.ps1` found on `PATH` and falls back to a managed distribution (`JekaDistribution`/`JekaDistributions`, cached under JeKa's cache dir `distributions/`; versions are listed from the download repos, minimum 0.11.67). On Windows it runs through PowerShell. The module/project SDK is passed via the `JEKA_JDK` env var. Output goes to the "Jeka console" tool window.
- `engine/ModulePathInfo` models the parent/child-base layout: standalone, parent, or child. A child sync runs from the parent dir with `-cb=<relativePath>`. Only bases declared through `_jeka.child-bases` in the root `jeka.properties` count as children (see `SyncAllAction.modulePathInfo` and its test).
- The JeKa core API (`dev.jeka.core.*`, e.g. `JkExternalToolApi`, `JkConstants`, `JkProperties`) is used in-process to read properties, locate iml files and query versions. It does not run builds.

Package layout under `dev.jeka.ide.intellij`:
- `extension/`: IntelliJ extension-point implementations: actions, completion contributors (Java dependency coordinates, `dependencies.txt`/`jeka.project.deps`, `jeka.properties`, run-config command line), run-line markers for Java/Kotlin/Properties, the `Jeka` run configuration type, the project wizard (`JekaModuleBuilder`), and tool windows (KBean explorer tree + console).
- `common/`: stateless helpers, mostly PSI utilities (`Psi*Helper`) for finding KBeans and their methods/fields, plus module/SDK/distribution helpers.
- `panel/`: Swing forms for the run/scaffold dialogs, settings and scaffold templates.
- `src/main/java/icons/JekaIcons`: icon constants referenced from `plugin.xml` as `JekaIcons.*`.

## Tests

Tests are plain JUnit 5 unit tests of pure logic, not IntelliJ fixture tests. `junit:junit:4.13.2` is on the test runtime classpath only because the IntelliJ test framework needs it to start. `src/test/java/.../gui/FormRunner` is a manual harness for previewing Swing panels.
