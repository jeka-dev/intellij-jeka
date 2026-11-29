/*
 * Copyright 2018-2019 original author or authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.jeka.ide.intellij.engine;

import dev.jeka.ide.intellij.common.JekaNotifications;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.wm.ToolWindowManager;
import dev.jeka.core.api.file.JkPathTree;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.api.utils.JkUtilsSystem;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.CmdHelper;
import dev.jeka.ide.intellij.common.JdksHelper;
import dev.jeka.ide.intellij.common.JekaDistribution;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.extension.action.OpenJekaConsoleAction;
import dev.jeka.ide.intellij.extension.toolwindow.JekaConsoleToolWindowFactory;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

/**
 * @author Jerome Angibaud
 */
@RequiredArgsConstructor
public final class JekaCommandRunner {

    private static final Logger LOG = Logger.getInstance(JekaCommandRunner.class);

    private enum Stage {
        first, retry
    }

    private final Project invokingProject;

    public static JekaCommandRunner getInstance(Project project) {
        return new JekaCommandRunner(project);
    }

    public void syncModule(ModulePathInfo modulePathInfo,
                            JekaDistribution jekaDistribution,
                            String qualifiedClassName,
                            boolean clearConsole,
                            @Nullable Module existingModule,
                            Runnable onFinish) {

        Task.Backgroundable task = new Task.Backgroundable(project(existingModule), "Sync JeKa") {

            @Override
            public void run(@NotNull ProgressIndicator indicator) {

                LOG.info("Sync module " + existingModule);

                indicator.setIndeterminate(true);
                indicator.setText("JeKa : synchronizing " + modulePathInfo.getActualPath().getFileName() + "...");
                runSync(
                        modulePathInfo,
                        jekaDistribution,
                        qualifiedClassName,
                        clearConsole,
                        true,
                        existingModule,
                        onFinish,
                        Stage.first
                );
            }
        };
        ProgressManager.getInstance().run(task);
    }

    public void scaffoldModule(Path moduleDir,
                               JekaDistribution jekaDistribution,
                               Module existingModule,
                               String extraArgs) {
        scaffoldModule(moduleDir, jekaDistribution, existingModule, extraArgs, null);
    }

    /**
     * Scaffolds then syncs the module.
     *
     * @param afterScaffold run with the module dir between scaffold and sync, in background, to adapt generated files.
     */
    public void scaffoldModule(Path moduleDir,
                               JekaDistribution jekaDistribution,
                               Module existingModule,
                               String extraArgs,
                               @Nullable Consumer<Path> afterScaffold) {
        Task.Backgroundable task = new Task.Backgroundable(project(existingModule), "Sync JeKa") {

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("JeKa :  Scaffolding " + moduleDir.getFileName() + "...");
                scaffoldModuleInternal(ModulePathInfo.ofParent(moduleDir), jekaDistribution, existingModule, extraArgs,
                        afterScaffold);
            }
        };
        ProgressManager.getInstance().run(task);

    }

    public void showRuntimeInformation(Module module) {
        Project project = project(module);
        Task.Backgroundable task = new Task.Backgroundable(project, "Sync JeKa") {

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                Path modulePath = Paths.get(ModuleHelper.getModuleDir(module).getPath());
                final GeneralCommandLine cmd = CmdHelper.createJekaCommandLine(JekaDistribution.ofBaseDir(modulePath));
                setJekaJDKEnv(cmd, module.getProject(), module);
                cmd.addParameters("--inspect", "--force", "--stacktrace");
                cmd.setWorkDirectory(modulePath.toFile());
                CmdHelper.execute(
                        project,
                        cmd,
                        true,
                        () -> getView(project).print("Done", ConsoleViewContentType.NORMAL_OUTPUT),
                        null);
            }
        };
        ProgressManager.getInstance().run(task);
        ToolWindowManager.getInstance(project).getToolWindow(JekaConsoleToolWindowFactory.ID).show(null);
    }

    private void scaffoldModuleInternal(ModulePathInfo modulePathInfo,
                                       JekaDistribution jekaDistribution,
                                       Module existingModule,
                                       String extraArgs,
                                       @Nullable Consumer<Path> adaptScaffoldedFiles) {
        Runnable afterScaffold = () -> {
            if (adaptScaffoldedFiles != null) {
                adaptScaffoldedFiles.accept(modulePathInfo.getActualPath());
            }

            // When creating a new project, if we do nothing after iml generated, the new module
            // does not take in account the generated iml
            Runnable afterGenerateIml = () -> refreshAfterIml(
                    modulePathInfo.getActualPath(), true, null);


            runSync(
                    modulePathInfo,
                    jekaDistribution,
                    null,
                    false,
                    false,
                    existingModule,
                    afterGenerateIml,
                    Stage.first
                    );
        };
        GeneralCommandLine cmdLine = CmdHelper.createJekaCommandLine(jekaDistribution);
        Project project = project(existingModule);
        setJekaJDKEnv(cmdLine, project(existingModule), existingModule);
        cmdLine.setWorkDirectory(modulePathInfo.getParentAbsPath().toFile());
        deleteBlankJekaProperties(modulePathInfo.getParentAbsPath());

        String interpolated = extraArgs.replace("${jeka.version}", JkUtilsString.nullToEmpty(jekaDistribution.getVersion()));
        cmdLine.addParameters(JkUtilsString.parseCommandline(interpolated));
        cmdLine.addParameters("--stacktrace", "--force");
        CmdHelper.execute(project, cmdLine, false, afterScaffold, null);
    }

    /*
     * JeKa scaffold keeps an existing jeka.properties untouched, so a blank one (such as the placeholder
     * created by the project wizard) would prevent the generated properties (project kbean, layout...) from
     * being written. The IDE would then only see 'jeka-src' as source folder.
     */
    private static void deleteBlankJekaProperties(Path baseDir) {
        Path jekaProperties = baseDir.resolve(JkConstants.PROPERTIES_FILE);
        try {
            if (Files.isRegularFile(jekaProperties) && Files.readString(jekaProperties).isBlank()) {
                Files.delete(jekaProperties);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void runSync(ModulePathInfo modulePathInfo,
                               JekaDistribution jekaDistribution,
                               String qualifiedClassName,
                               boolean clearConsole,
                               boolean cleanWork,
                               @Nullable  Module existingModule,
                               Runnable onFinish,
                               Stage stage) {

        Project project = project(existingModule);
        if (stage == Stage.first) {
            try {
                JdksHelper.setupSdks(project, modulePathInfo.getActualPath());
            } catch (RuntimeException e) {
                // Failures are notified to the user. They must not prevent the sync.
                LOG.warn("Cannot setup JDK for " + modulePathInfo.getActualPath(), e);
            }
        }
        GeneralCommandLine cmd = CmdHelper.createJekaCommandLine(jekaDistribution);
        cmd.setWorkDirectory(modulePathInfo.getParentAbsPath().toFile());
        setJekaJDKEnv(cmd, project, existingModule);
        cmd.addParameters("intellij:", "sync", "--duration");

        // If we run in a parent-child structure then indicate it
        String childRelativePath = modulePathInfo.getChildRelativePath();
        if (childRelativePath != null) {
            cmd.addParameters("-cb=" + childRelativePath);
        }
        if (cleanWork) {
            cmd.addParameters("-cw");
        }
        cmd.addParameters("--stacktrace", "--animations=false", "--no-ansi");
        if (stage == Stage.retry) {
            cmd.addParameters("--force");  // clean cache when retrying
        }

        if (qualifiedClassName != null && stage == Stage.first) {
            cmd.addParameter("--kbean=" + qualifiedClassName);  // If can not compile, the bean main not  e available cause not compiled
        }

        Runnable onFail = null;
        if (stage == Stage.first) {

            // if it fails, retry in safe mode (cleaning cache)
            onFail = () -> {
                JekaNotifications.create("Jeka sync first attempt failed on "
                                + modulePathInfo.getActualPath().getFileName()
                                + ".\n\nJeka has rerun sync by ignoring compilation error.", NotificationType.WARNING)
                        .addAction(new OpenJekaConsoleAction())
                        .notify(project);
                runSync(
                        modulePathInfo,
                        jekaDistribution,
                        qualifiedClassName,
                        false,
                        true,
                        existingModule,
                        onFinish,
                        Stage.retry);
            };
        } else if (stage == Stage.retry) {
            onFail = () -> {
                JekaNotifications.create("Jeka sync failed on " + modulePathInfo.getActualPath().getFileName()
                                + ".\nOpen Jeka Console to see details.", NotificationType.ERROR)
                        .addAction(new OpenJekaConsoleAction())
                        .notify(project);
            };
        }

        Runnable onSuccess = () -> refreshAfterIml(modulePathInfo.getActualPath(), false, onFinish);
        CmdHelper.execute(project, cmd, clearConsole, onSuccess, onFail);
    }

    private Project project(@Nullable Module existingModule) {
        if (existingModule != null) {
            return existingModule.getProject();
        }
        return invokingProject;
    }

    private ConsoleView getView(Project project) {
        return JekaConsoleToolWindowFactory.getConsoleView(project);
    }

    /**
     * @param refreshModuleTree <code>true</code> after a scaffold, to make the newly created files visible.
     *                          A plain sync only rewrites the .iml file, so only that file is refreshed:
     *                          a recursive refresh of the whole module dir makes the Project view collapse.
     */
    private void refreshAfterIml(Path moduleDir, boolean refreshModuleTree, Runnable onFinish) {

        // Dependencies may have changed
        invokingProject.getService(DependencyTreeService.class).invalidate(moduleDir);

        Path jekaSrcIdeaDir = moduleDir.resolve(JkConstants.JEKA_SRC_DIR).resolve(".idea");
        final Path imlFile;
        if (Files.exists(jekaSrcIdeaDir)) {
            imlFile = JkPathTree.of(jekaSrcIdeaDir).andMatching("*jeka-src.iml").stream().findFirst()
                    .orElseThrow(() -> new IllegalStateException("iml file not found in " + jekaSrcIdeaDir));
        } else {
            imlFile = JkExternalToolApi.getImlFile(moduleDir);
        }

        if (refreshModuleTree) {
            // This refresh is necessary, otherwise the scaffolded structure remains invisible
            VirtualFile vModuleDir = VirtualFileManager.getInstance().findFileByNioPath(moduleDir);
            VfsUtil.markDirtyAndRefresh(false, true, true, vModuleDir);
        } else {
            VirtualFile vImlFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(imlFile);
            if (vImlFile != null) {
                VfsUtil.markDirtyAndRefresh(false, false, false, vImlFile);
            }
        }

        Path projectDir = Paths.get(invokingProject.getBasePath());
        Path modulesXmlFile = projectDir.resolve(".idea/modules.xml");

        boolean changed = addModuleIfNeeded(modulesXmlFile, imlFile);
        if (changed) {

            VfsUtil.markDirtyAndRefresh(false, false, false,
                    VirtualFileManager.getInstance().findFileByNioPath(modulesXmlFile));

            // TODO use JKPathFile#touch instead
            boolean moduleCreated = false;
            while (!moduleCreated) {
                try {
                    Files.setLastModifiedTime(modulesXmlFile, FileTime.from(Instant.now()));
                    VfsUtil.markDirtyAndRefresh(false, false, false,
                            VirtualFileManager.getInstance().findFileByNioPath(modulesXmlFile));
                    ApplicationManager.getApplication().executeOnPooledThread(() -> {
                        try {
                            JkUtilsSystem.sleep(1000);
                            Files.setLastModifiedTime(modulesXmlFile, FileTime.from(Instant.now()));
                            VfsUtil.markDirtyAndRefresh(false, false, false,
                                    VirtualFileManager.getInstance().findFileByNioPath(modulesXmlFile));
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                Module module = ModuleManager.getInstance(invokingProject).findModuleByName(moduleDir.getFileName().toString());
                moduleCreated = module != null;
            }
        }

        // Sync (and scaffold) may change the KBeans, and a module created by the wizard is
        // displayed before being scaffolded. Wait for indexing, as the tree is computed from PSI.
        DumbService.getInstance(invokingProject).runWhenSmart(() -> {
            if (!invokingProject.isDisposed()) {
                invokingProject.getService(ExplorerTreeService.class).reloadAndRefresh();
            }
        });

        if (onFinish != null) {
            onFinish.run();
        }
    }

    private boolean addModuleIfNeeded(Path modulesXmlFile, Path imlFile) {
        Path projectDir = modulesXmlFile.getParent().getParent();
        return ModuleHelper.addModuleInModulesXml(projectDir, modulesXmlFile, imlFile);
    }

    // Makes JeKa run with the JDK of the module, or else of the project
    static void setJekaJDKEnv(GeneralCommandLine cmd, Project project, @Nullable Module module) {
        VirtualFile sdkRoot = ModuleHelper.getSdkRoot(project, module);
        if (sdkRoot != null && sdkRoot.exists()) {
            cmd.withEnvironment("JEKA_JDK", sdkRoot.getCanonicalPath());
        }
    }

}
