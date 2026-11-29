# JeKa Integration for IntelliJ

IntelliJ IDEA plugin for the [JeKa build tool](https://jeka.dev).
It lets you create, synchronize, explore and run JeKa projects without leaving the IDE.

The plugin targets IntelliJ IDEA 2026.3 and later, and supports Java and Kotlin projects.

## Features

### No JeKa installation needed

The plugin uses the `jeka` command found on your `PATH` if there is one.
Otherwise, it downloads and manages JeKa distributions itself.
You can choose or install a distribution under *Settings → Build, Execution, Deployment → Build Tools → Jeka*.

The module or project SDK is passed to JeKa, so builds run with the JDK configured in IntelliJ.

### New project wizard

JeKa is a build system in the **Java** and **Kotlin** new project wizards, beside Maven and Gradle.
Select *Java* or *Kotlin*, then *JeKa* as *Build system*.

Templates cover plain Java/Kotlin projects, Spring Boot (Java or Kotlin), base (script-only) projects and more.
A *Simple layout* option is available for project templates.
You can edit the templates or add your own.

![JeKa as build system in the New Project wizard](media/screenshot/wizard.png)

To add JeKa to an existing folder or module, right-click it in the Project view and choose **Scaffold ...**.

### IntelliJ synchronization

JeKa computes the module dependencies and generates the `.iml` files, and the plugin registers them in the project.

* Choose **Sync Jeka changes** in the editor or Project view context menu.
* A floating sync button appears in `jeka.properties`, `dependencies.txt` and `jeka.project.deps` when they are edited.
* Multi-module layouts, declared with `_jeka.child-bases`, are synchronized from the parent base.

### Jeka tool window

The *Jeka* tool window, on the right, shows each JeKa module with:

* the KBeans of the module, with their public methods and fields (multi-value fields such as `kotlin.preset` included),
* the commands declared as `jeka.cmd.*` in `jeka.properties`,
* the dependency trees: *compile*, *runtime*, *test* and *jeka-src* for project modules, *runtime* and *full* for base modules.

Double-click a method or a command to run it. Right-click to run, debug, or run with extra arguments.

![Jeka tool window with KBeans and dependency trees](media/screenshot/tool-window-deps.png)

JeKa output goes to the *Jeka console* tool window, at the bottom.

### Run and debug from the gutter

Run/debug icons appear in the editor gutter next to:

* KBean methods, in Java and Kotlin,
* `jeka.cmd.*` commands, in `jeka.properties`.

**Go to KBean source**, in the Project view context menu, opens the KBean class of a module.

### Jeka run configurations

A dedicated *Jeka* run configuration type runs any JeKa command line, with code completion on KBean names, methods and fields.
Gutter icons and the tool window create these configurations for you.

### Code completion

**Dependency coordinates in Java code**, in `@JkDep` (or the legacy `@JkInjectClasspath`) and wherever JeKa expects coordinates (`@JkDepSuggest`), completed from Maven Central:

![Completion of dependency coordinates in Java code](media/screenshot/completion-code-annotation.png)

**`dependencies.txt` and `jeka.project.deps` files**, for group ids, artifact ids and versions:

![Completion in dependencies.txt](media/screenshot/completion-dependencies.png)

**`jeka.properties`**, for KBean property keys and for dependency coordinates and versions (for example `jeka.inject.classpath`):

![Completion in jeka.properties](media/screenshot/completion-properties-deps.png)

KBean property keys in `jeka.properties` also link to the matching KBean field (Ctrl/Cmd+click), and unresolved keys are flagged.

## How to use it

A tutorial is available [here](https://jeka-dev.github.io/jeka/tutorials/gui-getting-started/#getting-started-with-jeka).

## Where to download

Install *JeKa* from the IntelliJ plugin marketplace (*Settings → Plugins → Marketplace*),
or download it from [plugins.jetbrains.com](https://plugins.jetbrains.com/plugin/24505-jeka).

## How to build

```bash
./gradlew buildPlugin    # plugin zip in build/distributions
./gradlew runIde         # sandbox IDE with the plugin installed
./gradlew test
```

The build needs a Java 25 toolchain.
It uses `jeka-core` from a local build of the [jeka](https://github.com/jeka-dev/jeka) repository (see `build.gradle.kts`).

## Resources

* [JeKa documentation](https://jeka-dev.github.io/jeka/)
* [Plugin page on JetBrains Marketplace](https://plugins.jetbrains.com/plugin/24505-jeka)
* [Uploading a plugin to the Marketplace](https://plugins.jetbrains.com/docs/marketplace/plugin-upload.html)
