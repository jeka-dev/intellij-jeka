package dev.jeka.ide.intellij.common;

import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.LanguageLevelProjectExtension;
import com.intellij.openapi.roots.ProjectRootManager;
import dev.jeka.core.tool.JkExternalToolApi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class JdksHelper {

    public static Sdk findSdkByName(String sdkName) {
        ProjectJdkTable jdkTable = ProjectJdkTable.getInstance();
        List<Sdk> sdks = jdkTable.getSdksOfType(JavaSdk.getInstance());
        for (Sdk sdk : sdks) {
            if (sdkName.trim().equals(sdk.getName())) {
                return sdk;
            }
        }
        return null;
    }

    public static List<String> availableSdkNames() {
        return  ProjectJdkTable.getInstance().getSdksOfType(JavaSdk.getInstance()).stream()
                .map(Sdk::getName)
                .toList();
    }

    /**
     * Makes sure the JDKs required by JeKa for the specified module exist in IntelliJ, and sets the project JDK
     * according to the root jeka.properties (jeka.java.version...), unless '@intellij.manageRootSdk=false'.
     * The JDK is installed if missing, so this must not be called from the EDT.
     */
    public static void setupSdks(Project project, Path moduleDir) {
        ensureSdk(project, JkExternalToolApi.getJdkInfo(moduleDir));  // the generated .iml may refer to it
        if (project.getBasePath() == null) {
            return;
        }
        Path projectBaseDir = Path.of(project.getBasePath());
        if (!JkExternalToolApi.isJekaManagingIntelliJRootSdk(projectBaseDir)) {
            return;
        }
        Sdk sdk = ensureSdk(project, JkExternalToolApi.getJdkInfo(projectBaseDir));
        ApplicationManager.getApplication().invokeLater(() -> {
            if (project.isDisposed()) {
                return;
            }
            ProjectRootManager projectRootManager = ProjectRootManager.getInstance(project);
            LanguageLevelProjectExtension languageLevelExtension = LanguageLevelProjectExtension.getInstance(project);
            boolean sameSdk = sdk.getName().equals(projectRootManager.getProjectSdkName());
            if (sameSdk && Boolean.TRUE.equals(languageLevelExtension.getDefault())) {
                return;
            }
            WriteAction.run(() -> {
                projectRootManager.setProjectSdk(sdk);
                languageLevelExtension.setDefault(true);  // language level of the project JDK
            });
        });
    }

    private static Sdk ensureSdk(Project project, JkExternalToolApi.JdkInfo jdkInfo) {
        String sdkName = jdkInfo.getSdkName();
        Sdk sdk = findSdkByName(sdkName);
        return sdk != null ? sdk : createJekaJdk(project, sdkName, jdkInfo);
    }

    public static Sdk createJekaJdk(
            Project project,
            String sdkName,
            JkExternalToolApi.JdkInfo jdkInfo) {

        ProjectJdkTable jdkTable = ProjectJdkTable.getInstance();
        JavaSdk javaSdk = JavaSdk.getInstance();
        if (!Files.exists(jdkInfo.jdkHome)) {

            JekaNotifications.notify(project, "Installing JDK " + jdkInfo.version + " " + jdkInfo.distribName,
                    NotificationType.INFORMATION);
            try {
                JkExternalToolApi.installJdk(jdkInfo.version, jdkInfo.distribName);
            } catch (Exception e) {
                JekaNotifications.notify(project, "Failed at installing JDK " + jdkInfo.version + " "
                        + jdkInfo.distribName, NotificationType.ERROR);
                throw e;
            }
        }
        // Registered synchronously, and only if absent, so that successive or concurrent syncs reuse it.
        // Must not be called from a thread holding a read action.
        Sdk[] result = new Sdk[1];
        ApplicationManager.getApplication().invokeAndWait(() -> WriteAction.run(() -> {
            Sdk existing = findSdkByName(sdkName);
            if (existing != null) {
                result[0] = existing;
                return;
            }
            Sdk sdk = javaSdk.createJdk(sdkName, jdkInfo.jdkHome.toString());
            jdkTable.addJdk(sdk);
            result[0] = sdk;
        }));
        return result[0];
    }

}
