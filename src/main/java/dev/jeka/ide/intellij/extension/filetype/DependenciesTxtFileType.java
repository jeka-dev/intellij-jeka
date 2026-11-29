package dev.jeka.ide.intellij.extension.filetype;

import com.intellij.ide.highlighter.custom.SyntaxTable;
import com.intellij.openapi.fileTypes.impl.AbstractFileType;
import icons.JekaIcons;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;

public class DependenciesTxtFileType extends AbstractFileType {

    public static final String NAME = "Jeka project dependencies";

    public DependenciesTxtFileType() {
        super(syntaxTable());
        setName(NAME);
    }

    @Override
    public @NotNull String getDescription() {
        return getName();
    }

    @Override
    public @NotNull String getName() {
        return "Jeka project dependencies";
    }

    @Override
    public @NotNull String getDefaultExtension() {
        return "deps";
    }

    @Override
    public Icon getIcon() {
        return JekaIcons.DEPENDENCIES_TXT;
    }

    private static SyntaxTable syntaxTable() {
        // yellow: 4
        // blue-green: 3
        // purple: 2
        // red:1

        SyntaxTable syntaxTable = new SyntaxTable();
        syntaxTable.addKeyword4("[compile]");
        syntaxTable.addKeyword4("[compile-only]");
        syntaxTable.addKeyword4("[runtime]");
        syntaxTable.addKeyword4("[test]");
        syntaxTable.addKeyword4("[processor]");
        syntaxTable.addKeyword3("[version]");
        syntaxTable.addKeyword1("!");
        syntaxTable.addKeyword1("!!");
        syntaxTable.addKeyword2("@pom");
        syntaxTable.setLineComment("#");
        return syntaxTable;
    }

}
