package dev.jeka.ide.intellij.common;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.OSProcessHandler;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.project.Project;
import dev.jeka.core.api.utils.JkUtilsSystem;
import dev.jeka.ide.intellij.extension.toolwindow.JekaConsoleToolWindowFactory;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

public class CmdHelper {

    public static void execute(Project project,
                       GeneralCommandLine cmd,
                       boolean clearView,
                       Runnable onSuccess,
                       Runnable onFailure) {
        OSProcessHandler handler;
        try {
            getView(project).print("Working dir: " + cmd.getWorkDirectory() + "\n",  ConsoleViewContentType.NORMAL_OUTPUT);
            handler = new OSProcessHandler(cmd);
            handler.addProcessListener(new ProcessListener() {

                @Override
                public void processTerminated(@NotNull ProcessEvent event) {
                    int exitCode = event.getExitCode();
                    if (exitCode != 0 && onFailure != null) {
                        getView(project).print("\nSync has failed.\n", ConsoleViewContentType.ERROR_OUTPUT);
                        onFailure.run();
                    } else if (exitCode == 0 && onSuccess != null) {
                        getView(project).print("\n", ConsoleViewContentType.NORMAL_OUTPUT);
                        onSuccess.run();
                    }
                }

            });
        } catch (ExecutionException e) {

            // Typically, no JeKa found to run: this is not a plugin error, and retrying would fail the same way
            getView(project).print("Cannot run JeKa: " + e.getMessage() + "\n", ConsoleViewContentType.ERROR_OUTPUT);
            JekaNotifications.notify(project, "Cannot run JeKa: " + e.getMessage()
                    + "<br/>Install JeKa (https://jeka.dev), or set <i>jeka.version</i> in jeka.properties.",
                    NotificationType.ERROR);
            return;
        } catch (RuntimeException e) {
            logError(project, e);
            throw e;
        }
        attachView(project, handler, clearView);
        handler.waitFor();
    }

    private static void logError(Project project, Exception e) {
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(os);
        e.printStackTrace(ps);
        try {
            String output = os.toString("UTF8");
            getView(project).print(output, ConsoleViewContentType.ERROR_OUTPUT);
        } catch (UnsupportedEncodingException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void attachView(Project project, OSProcessHandler handler, boolean clear) {
        getView(project).attachToProcess(handler);
        if (clear) {
            getView(project).clear();
        }
        handler.startNotify();
    }

    public static GeneralCommandLine createJekaCommandLine(JekaDistribution jekaDistribution) {
        String effectiveScriptPath = findJekaScriptInPath();
        if (effectiveScriptPath == null) {
            effectiveScriptPath = jekaDistribution.getScriptCmd();
        }
        if (JkUtilsSystem.IS_WINDOWS) {
            return new GeneralCommandLine("Powershell", "-File", effectiveScriptPath);
        } else {
            return new GeneralCommandLine(effectiveScriptPath);
        }
    }

    private static String findJekaScriptInPath() {
        String scriptName = JkUtilsSystem.IS_WINDOWS ? "jeka.ps1" : "jeka";
        String pathValue = System.getenv("PATH");
        String result = Arrays.stream(pathValue.split(File.pathSeparator))
                .map(folder -> Paths.get(folder).resolve(scriptName))
                .filter(Files::exists)
                .filter(Files::isRegularFile)
                .map(Path::toString)
                .findFirst().orElse(null);
        if (result == null) {
            Path standardPath = Paths.get(System.getProperty("user.home")).resolve(".jeka/bin").resolve(scriptName);
            return Files.exists(standardPath) ? standardPath.toString() : null;
        }
        return result;
    }

    private static ConsoleView getView(Project project) {
        return JekaConsoleToolWindowFactory.getConsoleView(project);
    }
}
