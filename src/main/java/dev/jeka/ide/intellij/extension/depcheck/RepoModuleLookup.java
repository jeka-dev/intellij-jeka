package dev.jeka.ide.intellij.extension.depcheck;

import com.intellij.openapi.diagnostic.Logger;
import dev.jeka.core.api.depmanagement.JkRepo;
import dev.jeka.core.api.depmanagement.JkRepoSet;
import dev.jeka.core.api.http.JkHttpRequest;
import dev.jeka.core.api.http.JkHttpResponse;

import java.util.Collections;
import java.util.HashMap;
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

    private static final Map<String, FactsEntry> FACTS_CACHE = new ConcurrentHashMap<>();

    private record FactsEntry(PomReader.Facts facts, long time) {
    }

    private static final Map<String, ManagedEntry> MANAGED_CACHE = new ConcurrentHashMap<>();

    private record ManagedEntry(Set<String> modules, long time) {
    }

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
        String key = repoKey(repos) + "|" + moduleId;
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

    /**
     * Returns the packaging, BOM nature and relocation of the given module version, read from its POM.
     * Returns null when they can't be told, because its POM could not be fetched.
     */
    static PomReader.Facts pomFacts(JkRepoSet repos, String moduleId, String version) {
        String key = repoKey(repos) + "|" + moduleId + ":" + version;
        long now = System.currentTimeMillis();
        FactsEntry entry = FACTS_CACHE.get(key);
        if (entry != null && now - entry.time < (entry.facts != null ? TTL_MILLIS : INCOMPLETE_TTL_MILLIS)) {
            return entry.facts;
        }
        int colon = moduleId.indexOf(':');
        PomReader.Facts facts = PomReader.facts(moduleId.substring(0, colon), moduleId.substring(colon + 1),
                version, (group, name, pomVersion) -> fetchPom(repos, group, name, pomVersion));
        FACTS_CACHE.put(key, new FactsEntry(facts, now));
        return facts;
    }

    /**
     * Returns the {@code group:name} of the modules managed by the given BOM, or null when it can't be told
     * because a POM could not be fetched.
     */
    static Set<String> managedModules(JkRepoSet repos, String moduleId, String version) {
        String key = repoKey(repos) + "|" + moduleId + ":" + version;
        long now = System.currentTimeMillis();
        ManagedEntry entry = MANAGED_CACHE.get(key);
        if (entry != null && now - entry.time < (entry.modules != null ? TTL_MILLIS : INCOMPLETE_TTL_MILLIS)) {
            return entry.modules;
        }
        int colon = moduleId.indexOf(':');
        Set<String> modules = PomReader.resolve(moduleId.substring(0, colon), moduleId.substring(colon + 1),
                version, (group, name, pomVersion) -> fetchPom(repos, group, name, pomVersion));
        MANAGED_CACHE.put(key, new ManagedEntry(modules, now));
        return modules;
    }

    // Returns the content of the POM from the first repository having it, or null.
    private static String fetchPom(JkRepoSet repos, String group, String name, String version) {
        if (group == null || name == null || version == null) {
            return null;
        }
        String path = group.replace('.', '/') + "/" + name + "/" + version + "/" + name + "-" + version + ".pom";
        for (JkRepo repo : repos.getRepos()) {
            if (repo.isIvyRepo()) {
                continue;
            }
            try {
                Map<String, String> headers = new HashMap<>(repo.getHttpHeaders());
                JkRepo.JkRepoCredentials credentials = repo.getCredentials();
                if (credentials != null && credentials.toAuthorizationHeader() != null) {
                    headers.putIfAbsent("Authorization", credentials.toAuthorizationHeader());
                }
                JkHttpResponse response = JkHttpRequest.of(repo.getUrl() + "/" + path)
                        .addHeaders(headers)
                        .execute();
                if (!response.isError()) {
                    return response.getBody();
                }
            } catch (RuntimeException e) {
                LOGGER.debug("Fail to fetch the POM of " + group + ":" + name + ":" + version
                        + " from " + repo.getUrl(), e);
            }
        }
        return null;
    }

    private static String repoKey(JkRepoSet repos) {
        return repos.getRepos().stream()
                .map(repo -> String.valueOf(repo.getUrl()))
                .collect(Collectors.joining(","));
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
