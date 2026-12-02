package dev.jeka.ide.intellij.extension.depcheck;

/**
 * A dependency coordinate whose existence can be checked against the download repositories.
 *
 * @param moduleId     the {@code group:name} part
 * @param version      the version to check, or null when there is none or it can't be checked
 *                     (unspecified, dynamic or a range)
 * @param versionStart the offset of the version in the coordinate text, or -1 when {@code version} is null
 */
record CheckedCoordinate(String moduleId, String version, int versionStart) {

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
        String base = text.endsWith(AT_POM) ? text.substring(0, text.length() - AT_POM.length()) : text;
        if (base.contains("@")) {
            return null;
        }
        String[] parts = base.split(":", -1);
        if (parts.length < 2 || parts.length > 5 || parts[0].isBlank() || parts[1].isBlank()) {
            return null;
        }
        String moduleId = parts[0] + ":" + parts[1];
        if (parts.length == 2) {
            return new CheckedCoordinate(moduleId, null, -1);
        }
        String version = parts[parts.length - 1];
        if (!isCheckableVersion(version)) {
            return new CheckedCoordinate(moduleId, null, -1);
        }
        return new CheckedCoordinate(moduleId, version, base.lastIndexOf(':') + 1);
    }

    private static boolean isCheckableVersion(String version) {
        return !version.isBlank()
                && !version.equals("?")
                && !version.endsWith("+")
                && !version.startsWith("latest.")
                && version.chars().noneMatch(c -> "[](),".indexOf(c) >= 0);
    }
}
