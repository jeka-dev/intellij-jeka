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

package dev.jeka.ide.intellij.extension.action;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import dev.jeka.core.api.system.JkProperties;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.JekaDistribution;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.engine.JekaCommandRunner;
import dev.jeka.ide.intellij.engine.ModulePathInfo;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Optional;

/**
 * @author Jerome Angibaud
 */
public class SyncAllAction extends AnAction {

    public static final SyncAllAction INSTANCE = new SyncAllAction();

    private SyncAllAction() {
        super("Sync All Jeka Modules", "Synchronize all iml files in JeKa modules", AllIcons.Actions.BuildLoadChanges);
    }

    @Override
    public void actionPerformed(AnActionEvent event) {
        Project project = event.getProject();
        exec(project);
    }

    public static void exec(Project project) {
        Module[] modules = ModuleManager.getInstance(project).getSortedModules();
        Runnable nextStep = null;

        @Nullable Path rootPath = Optional.ofNullable(project.getBasePath())
                .map(Path::of)
                .orElse(null);

        JekaCommandRunner jekaCommandRunner = JekaCommandRunner.getInstance(project);
        for (int i = modules.length-1; i >=0; i--) {
            Module module = modules[i];
            VirtualFile moduleDir = ModuleHelper.getModuleDir(module);
            if (moduleDir == null) {
                continue;
            }
            Path modulePath = moduleDir.toNioPath().toAbsolutePath().normalize();
            if (!JkExternalToolApi.isJekaProject(modulePath)) {
                continue;  // e.g. a Maven or Gradle module
            }
            JkProperties jekaProperties = JkExternalToolApi.getProperties(modulePath);
            String skipProp = jekaProperties.getTrimmedNonBlank(JkConstants.JEKA_IDE_SKIP_SYNC_PROP);
            if ("true".equals(skipProp)) {
                continue;
            }
            final Runnable next = nextStep;
            final boolean clear = i == 0;
            JekaDistribution jekaDistribution = JekaDistribution.ofBaseDir(modulePath);


            final ModulePathInfo modulePathInfo = modulePathInfo(rootPath, modulePath);
            nextStep = () -> jekaCommandRunner.syncModule(
                    modulePathInfo,
                    jekaDistribution,
                    null,
                    clear,
                    module,
                    next
            );
        }
        final Runnable runnable = nextStep;
        ApplicationManager.getApplication().invokeAndWait(() -> {
            if (runnable != null) {
                runnable.run();
            }
        });
    }

    /*
     * JeKa runs a module from the project root with '-cb' only if the root declares it in '_jeka.child-bases'.
     * Other modules run from their own directory, as JeKa rejects '-cb' on a directory that is not a child base.
     */
    static ModulePathInfo modulePathInfo(@Nullable Path rootPath, Path modulePath) {
        if (rootPath == null) {
            return ModulePathInfo.ofStandalone(modulePath);
        }
        Path absRootPath = rootPath.toAbsolutePath().normalize();
        if (absRootPath.equals(modulePath) || !JkExternalToolApi.getChildPaths(absRootPath).contains(modulePath)) {
            return ModulePathInfo.ofStandalone(modulePath);
        }
        return ModulePathInfo.of(modulePath, absRootPath.relativize(modulePath).toString());
    }

}
