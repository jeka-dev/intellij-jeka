package dev.jeka.ide.intellij.extension.depcheck;

import com.intellij.openapi.diagnostic.Logger;
import dev.jeka.core.api.depmanagement.JkRepo;
import dev.jeka.core.api.depmanagement.JkRepoSet;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Looks up the versions of a module in the download repositories, with a cache, because highlighting
 * runs again after each edit.
 */
final class RepoModuleLookup {

    private static final Logger LOGGER = Logger.getInstance(RepoModuleLookup.class);

    private static final long TTL_MILLIS = 10 * 60 * 1000;

    // Lookups that could not query every repository are retried sooner.
    private static final long INCOMPLETE_TTL_MILLIS = 60 * 1000;

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();

    private record Entry(Result result, long time) {
    }

    /**
     * @param versions the versions found in all the repositories that could be queried
     * @param complete false when a repository could not be queried (network error, Ivy repository...),
     *                 so that a missing module or version can't be asserted
     */
    record Result(Set<String> versions, boolean complete) {

        boolean moduleMissing() {
            return complete && versions.isEmpty();
        }

        boolean versionMissing(String version) {
            return complete && !versions.isEmpty() && !versions.contains(version);
        }
    }

    private RepoModuleLookup() {
    }

    static Result lookup(JkRepoSet repos, String moduleId) {
        String key = repos.getRepos().stream()
                .map(repo -> String.valueOf(repo.getUrl()))
                .collect(Collectors.joining(",")) + "|" + moduleId;
        long now = System.currentTimeMillis();
        Entry entry = CACHE.get(key);
        if (entry != null) {
            long ttl = entry.result.complete() ? TTL_MILLIS : INCOMPLETE_TTL_MILLIS;
            if (now - entry.time < ttl) {
                return entry.result;
            }
        }
        Result result = query(repos, moduleId);
        CACHE.put(key, new Entry(result, now));
        return result;
    }

    private static Result query(JkRepoSet repos, String moduleId) {
        Set<String> versions = new LinkedHashSet<>();
        boolean complete = true;
        for (JkRepo repo : repos.getRepos()) {
            // Versions are read from maven-metadata.xml, which Ivy repositories don't have.
            if (repo.isIvyRepo()) {
                complete = false;
                continue;
            }
            try {
                versions.addAll(repo.findVersionsOf(moduleId));
            } catch (RuntimeException e) {
                LOGGER.debug("Fail to fetch versions of " + moduleId + " from " + repo.getUrl(), e);
                complete = false;
            }
        }
        return new Result(Collections.unmodifiableSet(versions), complete);
    }
}
