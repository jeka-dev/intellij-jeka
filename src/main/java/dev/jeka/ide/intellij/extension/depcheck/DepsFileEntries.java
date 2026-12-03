package dev.jeka.ide.intellij.extension.depcheck;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a jeka.project.deps file into entries, following the rules of JeKa's {@code JkDependenciesTxt}:
 * '#' starts a comment and '[...]' is a section header.
 */
final class DepsFileEntries {

    static final String VERSION_SECTION = "version";

    /**
     * @param section the section the entry belongs to, without brackets ("" before the first header)
     * @param text    the trimmed entry, without comment
     * @param start   the offset of the entry in the file
     */
    record Entry(String section, String text, int start) {

        boolean inVersionSection() {
            return VERSION_SECTION.equals(section);
        }
    }

    private DepsFileEntries() {
    }

    static List<Entry> of(String fileText) {
        List<Entry> result = new ArrayList<>();
        String section = "";
        int lineStart = 0;
        while (lineStart <= fileText.length()) {
            int lineEnd = fileText.indexOf('\n', lineStart);
            if (lineEnd < 0) {
                lineEnd = fileText.length();
            }
            String line = fileText.substring(lineStart, lineEnd);
            int hash = line.indexOf('#');
            String content = hash >= 0 ? line.substring(0, hash) : line;
            String trimmed = content.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                section = trimmed.substring(1, trimmed.length() - 1);
            } else if (!trimmed.isEmpty()) {
                result.add(new Entry(section, trimmed, lineStart + content.indexOf(trimmed)));
            }
            lineStart = lineEnd + 1;
        }
        return result;
    }
}
