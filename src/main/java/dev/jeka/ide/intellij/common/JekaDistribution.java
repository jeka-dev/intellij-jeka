package dev.jeka.ide.intellij.common;


import dev.jeka.core.api.depmanagement.JkVersion;
import dev.jeka.core.api.file.JkPathFile;
import dev.jeka.core.api.system.JkLocator;
import dev.jeka.core.api.system.JkProperties;
import dev.jeka.core.api.utils.JkUtilsPath;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.api.utils.JkUtilsSystem;
import dev.jeka.core.api.utils.JkUtilsZip;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import lombok.Getter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class JekaDistribution {

    static final String MAIN_REPO_URL = "https://repo.maven.apache.org/maven2";

    static final String SNAPSHOT_REPO_URL = "https://oss.sonatype.org/content/repositories/snapshots";

    @Getter
    private final String version;

    private final String distribLocation;

    public JekaDistribution(String version, String distribLocation)   {
        this.version = JkUtilsString.blankToNull(version);
        this.distribLocation = distribLocation;
    }

    public static JekaDistribution ofBaseDir(Path baseDir) {
        Path jekaProperty = baseDir.resolve(JkConstants.PROPERTIES_FILE);
        if (!Files.exists(jekaProperty)) {
            return new JekaDistribution(null, null);
        }
        JkProperties fullProps = JkExternalToolApi.getProperties(baseDir);
        String version = fullProps.get("jeka.version");
        String location = null;
        if (!JkUtilsString.isBlank(version)) {
            String specificJdkPathProp = "jeka.jdk." + version.trim();
            location = fullProps.get(specificJdkPathProp);
            location = JkUtilsString.isBlank(location) ? null : location.trim();
        }
        return new JekaDistribution(version, location);
    }

    public static JekaDistribution ofVersion(String version) {
        return new JekaDistribution(version, null);
    }

    public String getScriptCmd() {
        String scriptName = JkUtilsSystem.IS_WINDOWS ? "jeka.ps1" : "jeka";
        if (distribLocation != null) {
            Path commandPath = Paths.get(distribLocation).resolve("bin").resolve(scriptName);
            if (!Files.exists(commandPath)) {
                throw new IllegalStateException("Script " + commandPath + " not found");
            }
            return commandPath.toString();
        }
        if (JkUtilsString.isBlank(version)) {
            return scriptName;
        }
        Path distribDir = JkLocator.getCacheDir().resolve("distributions").resolve(version);
        if (!Files.exists(distribDir.resolve("bin/jeka")) /*|| JkVersion.of(version).isSnapshot()*/) {
            JkUtilsPath.deleteIfExistsSafely(distribDir);
            String repoUrl = JkVersion.of(version).isSnapshot() ? SNAPSHOT_REPO_URL : MAIN_REPO_URL;
            String downloadUrl = String.format("%s/dev/jeka/jeka-core/%s/jeka-core-%s-distrib.zip",
                    repoUrl, version, version);
            JkUtilsZip.unzipUrl(downloadUrl, "", distribDir);
            if (!JkUtilsSystem.IS_WINDOWS) {
                JkPathFile.of(distribDir.resolve("bin/jeka")).setPosixExecPermissions();
                try {
                    JkPathFile.of(distribDir.resolve("bin/jeka-update")).setPosixExecPermissions();
                } catch (Exception e) {
                    // TODO lor warn

                }
            }

        }
        return distribDir.resolve("bin").resolve(scriptName).toString();
    }

}
