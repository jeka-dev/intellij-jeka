package dev.jeka.ide.intellij.extension.depcheck;

/**
 * A dependency coordinate whose existence can be checked against the download repositories.
 *
 * @param moduleId     the {@code group:name} part
 * @param version      the version to check, or null when there is none or it can't be checked
 *                     (unspecified, dynamic or a range)
 * @param versionStart the offset of the version in the coordinate text, or -1 when {@code version} is null
 * @param pom          true when the coordinate is declared with the pom type ({@code @pom} or {@code ::pom:}),
 *                     which JeKa needs to import it as a BOM
 * @param plain        true for a plain {@code group:name:version}, which designates the main artifact (jar...)
 */
record CheckedCoordinate(String moduleId, String version, int versionStart, boolean pom, boolean plain) {

    CheckedCoordinate(String moduleId, String version, int versionStart) {
        this(moduleId, version, versionStart, false, false);
    }

    CheckedCoordinate(String moduleId, String version, int versionStart, boolean pom) {
        this(moduleId, version, versionStart, pom, false);
    }

    private static final String AT_POM = "@pom";

    /**
     * Parses a coordinate written in one of the forms accepted by JeKa's {@code JkCoordinate.of}.
     * Returns null when the text is not a coordinate that can be checked: a file path, a coordinate
     * with an unresolved {@code ${...}} placeholder, or anything malformed.
     */
    static CheckedCoordinate parse(String text) {
        if (text == null || text.isBlank() || text.contains("${")
                || text.chars().anyMatch(Character::isWhitespace)
                || text.contains("/") || text.contains("\\")) {
            return null;
        }
        boolean atPom = text.endsWith(AT_POM);
        String base = atPom ? text.substring(0, text.length() - AT_POM.length()) : text;
        if (base.contains("@")) {
            return null;
        }
        String[] parts = base.split(":", -1);
        // A '*' is a wildcard of the [version] section, matching several modules.
        if (parts.length < 2 || parts.length > 5 || parts[0].isBlank() || parts[1].isBlank()
                || parts[1].contains("*")) {
            return null;
        }
        String moduleId = parts[0] + ":" + parts[1];
        // group:name:classifiers:extension:version
        boolean pom = atPom || (parts.length == 5 && parts[3].equalsIgnoreCase("pom"));
        if (parts.length == 2) {
            return new CheckedCoordinate(moduleId, null, -1, pom);
        }
        String version = parts[parts.length - 1];
        if (!isCheckableVersion(version)) {
            return new CheckedCoordinate(moduleId, null, -1, pom);
        }
        return new CheckedCoordinate(moduleId, version, base.lastIndexOf(':') + 1, pom, !pom && parts.length == 3);
    }

    /**
     * Returns true when the coordinate text declares no version at all, as {@code group:name}, so that
     * the version must be provided elsewhere.
     */
    static boolean hasNoVersion(String text) {
        String base = text.endsWith(AT_POM) ? text.substring(0, text.length() - AT_POM.length()) : text;
        String[] parts = base.split(":", -1);
        return parts.length == 2 || parts[parts.length - 1].isBlank();
    }

    private static boolean isCheckableVersion(String version) {
        return !version.isBlank()
                && !version.equals("?")
                && !version.endsWith("+")
                && !version.startsWith("latest.")
                && version.chars().noneMatch(c -> "[](),".indexOf(c) >= 0);
    }
}
