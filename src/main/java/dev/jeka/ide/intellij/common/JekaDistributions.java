package dev.jeka.ide.intellij.common;

import com.intellij.openapi.diagnostic.Logger;
import dev.jeka.core.api.depmanagement.*;
import dev.jeka.core.api.system.JkLocator;
import dev.jeka.core.api.system.JkProperties;
import dev.jeka.core.api.utils.JkUtilsPath;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkExternalToolApi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;

public class JekaDistributions {

    private static final Logger LOG = Logger.getInstance(JekaDistributions.class);

    private static final JkVersion LOWEST_VERSION = JkVersion.of("0.11.67");

    public static JekaDistribution getDefault() {
        String version = getLatestVersionInstalled();
        if (version == null) {
            version = searchVersionsSortedByDesc().get(0);
        }
        LOG.info("Use " + version +  " as default JeKa version");
        return get(version);
    }

    public static JekaDistribution get(String version) {
        return new JekaDistribution(JkUtilsString.blankToNull(version), null);
    }

    public static Path getDistributionsDir() {
        return JkLocator.getCacheDir().resolve("distributions");
    }

    public static List<String> searchVersionsSortedByDesc() {
        JkProperties props = JkExternalToolApi.getGlobalProperties();
        JkRepoSet downloadRepos = JkRepoProperties.of(props).getDownloadRepos();
        List<String> allVersions = downloadRepos.findVersionsOf("dev.jeka:jeka-core");
        List<String> sorted = allVersions.stream()
                .map(JkVersion::of)
                .filter(version -> version.isGreaterThan(LOWEST_VERSION) || version.equals(LOWEST_VERSION))
                .sorted(Comparator.reverseOrder())
                .map(JkVersion::toString)
                .toList();
        return sorted;
    }

    private static String getLatestVersionInstalled() {
        Path wrapperCacheDir = getDistributionsDir();
        if (!Files.exists(wrapperCacheDir)) {
            return null;
        }
        LinkedList<String> distribRoots = JkUtilsPath.listDirectChildren(wrapperCacheDir).stream()
                .map(path -> path.getFileName().toString())
                .sorted()
                .collect(Collectors.toCollection(LinkedList::new));
        if (distribRoots.isEmpty()) {
            return null;
        }
        return distribRoots.getLast();
    }

}
