package dev.jeka.ide.intellij.engine;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.execution.process.ProcessOutput;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.CmdHelper;
import dev.jeka.ide.intellij.common.JekaDistribution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Resolves the dependency trees of JeKa modules: by running 'jeka project: depTreeAsXml' for project modules,
 * and in this process, with JkExternalToolApi#depsAsXml, for base modules.
 * Results are cached per module dir, until the module is synced again or its dependency declarations change.
 */
@Service(Service.Level.PROJECT)
public final class DependencyTreeService {

    private static final Logger LOG = Logger.getInstance(DependencyTreeService.class);

    /**
     * Purpose of the jeka-src classpath, added to the ones of project modules.
     */
    public static final String JEKA_SRC_PURPOSE = "jeka-src";

    /**
     * A resolved dependency, along its transitive dependencies.
     */
    public record ResolvedDependency(String moduleId, String declaredVersion, String resolvedVersion,
                                     boolean evicted, List<ResolvedDependency> children) {
    }

    /**
     * Kind of module, according to the KBean building it, which tells how dependencies are declared.
     */
    public enum ModuleKind {

        PROJECT("compile, runtime and test dependencies, and jeka-src classpath"),

        BASE("exported dependencies, and full jeka-src classpath");

        public final String description;

        ModuleKind(String description) {
            this.description = description;
        }
    }

    /**
     * Dependency trees by purpose, in the order provided by JeKa: 'compile', 'runtime', 'test', then 'jeka-src'
     * for project modules, 'exported', 'full' for base modules.
     */
    public record DependencyTrees(Map<String, List<ResolvedDependency>> byPurpose, Map<String, String> errorByPurpose) {

        public DependencyTrees(Map<String, List<ResolvedDependency>> byPurpose) {
            this(byPurpose, Map.of());
        }

        /**
         * Returns the error that prevented resolving the dependencies of the specified purpose, or null.
         */
        @Nullable
        public String errorOf(String purpose) {
            return errorByPurpose.get(purpose);
        }
    }

    private final Project project;

    private final Map<Path, DependencyTrees> cache = new ConcurrentHashMap<>();

    // Incremented on each invalidation, so a resolution started before is not cached
    private final AtomicLong generation = new AtomicLong();

    public DependencyTreeService(Project project) {
        this.project = project;
    }

    @Nullable
    public DependencyTrees getCached(Path moduleDir) {
        return cache.get(moduleDir);
    }

    public void invalidate(Path moduleDir) {
        generation.incrementAndGet();
        cache.remove(moduleDir);
    }

    /**
     * Invalidates the modules containing the specified file.
     */
    public void invalidateContaining(Path file) {
        generation.incrementAndGet();
        cache.keySet().removeIf(file::startsWith);
    }

    /**
     * Resolves the dependency trees in background. Exactly one of the callbacks is invoked, from the EDT,
     * unless the project is closed meanwhile.
     */
    public void resolve(@Nullable Module module, Path moduleDir, ModuleKind moduleKind,
                        Consumer<DependencyTrees> onSuccess, Consumer<String> onFailure) {
        long startGeneration = generation.get();
        // Saving documents requires the write-intent lock, which the caller may not hold (e.g. tree expansion
        // listeners), while runnables passed to invokeLater do.
        ApplicationManager.getApplication().invokeLater(() -> {
            FileDocumentManager.getInstance().saveAllDocuments();  // JeKa reads dependency declarations from disk
            queueResolution(module, moduleDir, moduleKind, startGeneration, onSuccess, onFailure);
        }, project.getDisposed());
    }

    private void queueResolution(@Nullable Module module, Path moduleDir, ModuleKind moduleKind, long startGeneration,
                                 Consumer<DependencyTrees> onSuccess, Consumer<String> onFailure) {
        String title = "Resolving dependencies of " + moduleDir.getFileName();
        new Task.Backgroundable(project, title, true) {

            private DependencyTrees result;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                result = doResolve(module, moduleDir, moduleKind);
                if (generation.get() == startGeneration) {
                    cache.put(moduleDir, result);
                }
            }

            @Override
            public void onSuccess() {
                onSuccess.accept(result);
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                onFailure.accept(error.getMessage());
            }

            @Override
            public void onCancel() {
                onFailure.accept("Dependency resolution cancelled");
            }
        }.queue();
    }

    private DependencyTrees doResolve(@Nullable Module module, Path moduleDir, ModuleKind moduleKind) {
        return switch (moduleKind) {
            case PROJECT -> withJekaSrcDependencies(resolveWithCommand(module, moduleDir), moduleDir);
            case BASE -> resolveInProcess(moduleDir);
        };
    }

    // Adds the classpath of jeka-src, under the 'jeka-src' purpose. If it can't be resolved, the error is
    // reported for this purpose only, so that project dependencies are still displayed.
    private static DependencyTrees withJekaSrcDependencies(DependencyTrees trees, Path moduleDir) {
        Map<String, List<ResolvedDependency>> byPurpose = new LinkedHashMap<>(trees.byPurpose());
        Map<String, String> errorByPurpose = new LinkedHashMap<>(trees.errorByPurpose());
        try {
            byPurpose.put(JEKA_SRC_PURPOSE, resolveInProcess(moduleDir).byPurpose().getOrDefault("full", List.of()));
        } catch (IllegalStateException e) {
            byPurpose.put(JEKA_SRC_PURPOSE, List.of());
            errorByPurpose.put(JEKA_SRC_PURPOSE, e.getMessage());
        }
        return new DependencyTrees(byPurpose, errorByPurpose);
    }

    // Base dependencies are only declared (in jeka-src and jeka.properties), so JeKa resolves them
    // in this process. Versionless dev.jeka dependencies (plugins) get the JeKa version of the module.
    private static DependencyTrees resolveInProcess(Path moduleDir) {
        try {
            return parse(JkExternalToolApi.depsAsXml(moduleDir, jekaVersionOf(moduleDir)));
        } catch (RuntimeException e) {
            LOG.info("Dependency resolution failed for " + moduleDir, e);
            throw new IllegalStateException("Dependency resolution failed: " + e.getMessage(), e);
        }
    }

    // 'jeka.version' of the module, possibly inherited, or null if unspecified or not a released version ('.')
    @Nullable
    private static String jekaVersionOf(Path moduleDir) {
        String version = JekaDistribution.ofBaseDir(moduleDir).getVersion();
        if (version == null || version.isBlank() || version.trim().equals(".")) {
            return null;
        }
        return version.trim();
    }

    // Project dependencies may be set up by KBeans, so they are resolved by running JeKa on the module
    private DependencyTrees resolveWithCommand(@Nullable Module module, Path moduleDir) {
        Path outputFile;
        try {
            outputFile = Files.createTempFile("jeka-dep-tree-", ".xml");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try {
            GeneralCommandLine cmd = CmdHelper.createJekaCommandLine(JekaDistribution.ofBaseDir(moduleDir));
            cmd.setWorkDirectory(moduleDir.toFile());
            JekaCommandRunner.setJekaJDKEnv(cmd, project, module);
            cmd.addParameters("project:", "depTreeAsXml", "outputFile=" + outputFile,
                    "--no-ansi", "--animations=false");
            ProcessOutput output = new CapturingProcessHandler(cmd)
                    .runProcessWithProgressIndicator(ProgressManager.getInstance().getProgressIndicator());
            if (output.isCancelled()) {
                throw new IllegalStateException("Dependency resolution cancelled");
            }
            if (output.getExitCode() != 0 || Files.size(outputFile) == 0) {
                String allOutput = output.getStdout() + "\n" + output.getStderr();
                LOG.info("Dependency resolution failed, exit code " + output.getExitCode() + ", running "
                        + cmd.getCommandLineString() + " in " + moduleDir + "\n" + allOutput);
                throw new IllegalStateException("Dependency resolution failed: " + lastLines(allOutput)
                        + "\nCommand: " + cmd.getCommandLineString());
            }
            return parse(outputFile);
        } catch (ExecutionException | IOException e) {
            throw new IllegalStateException("Dependency resolution failed: " + e.getMessage(), e);
        } finally {
            try {
                Files.deleteIfExists(outputFile);
            } catch (IOException ignored) {
                // a temp file
            }
        }
    }

    static DependencyTrees parse(Path xmlFile) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setExpandEntityReferences(false);
            return parse(factory.newDocumentBuilder().parse(xmlFile.toFile()));
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read dependency tree: " + e.getMessage(), e);
        }
    }

    /*
     * Parses the xml produced by 'depTreeAsXml' or JkExternalToolApi#depsAsXml :
     * <dependencies>
     *     <rootDependency purpose="compile">
     *         <dependency moduleId="..." declaredVersion="..." resolvedVersion="..." [evicted="true"]>...
     */
    static DependencyTrees parse(Document document) {
        Map<String, List<ResolvedDependency>> byPurpose = new LinkedHashMap<>();
        for (Element rootDependency : childElements(document.getDocumentElement(), "rootDependency")) {
            byPurpose.put(rootDependency.getAttribute("purpose"), dependenciesOf(rootDependency));
        }
        return new DependencyTrees(byPurpose);
    }

    private static List<ResolvedDependency> dependenciesOf(Element parent) {
        List<ResolvedDependency> result = new ArrayList<>();
        for (Element element : childElements(parent, "dependency")) {
            if (!element.hasAttribute("moduleId")) {
                continue;  // not a module dependency (e.g. a local jar): no coordinates to display
            }
            result.add(new ResolvedDependency(
                    element.getAttribute("moduleId"),
                    element.getAttribute("declaredVersion"),
                    element.getAttribute("resolvedVersion"),
                    "true".equals(element.getAttribute("evicted")),
                    Collections.unmodifiableList(dependenciesOf(element))));
        }
        return Collections.unmodifiableList(result);
    }

    private static List<Element> childElements(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element && name.equals(element.getTagName())) {
                result.add(element);
            }
        }
        return result;
    }

    private static String lastLines(String text) {
        List<String> lines = text.strip().lines().toList();
        return String.join("\n", lines.subList(Math.max(0, lines.size() - 5), lines.size()));
    }

}
