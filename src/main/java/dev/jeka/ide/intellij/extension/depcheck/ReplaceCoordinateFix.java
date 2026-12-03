package dev.jeka.ide.intellij.extension.depcheck;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.codeInsight.intention.PriorityAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;

/**
 * Replaces a coordinate, e.g. with the one a module is relocated to.
 */
class ReplaceCoordinateFix implements IntentionAction, PriorityAction {

    private final TextRange range;

    private final String replacement;

    ReplaceCoordinateFix(TextRange range, String replacement) {
        this.range = range;
        this.replacement = replacement;
    }

    @Override
    public @NotNull String getText() {
        return "Replace with '" + replacement + "'";
    }

    @Override
    public @NotNull String getFamilyName() {
        return "Replace dependency coordinate";
    }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        Document document = editor == null ? null : editor.getDocument();
        return document != null && range.getEndOffset() <= document.getTextLength();
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        editor.getDocument().replaceString(range.getStartOffset(), range.getEndOffset(), replacement);
        PsiDocumentManager.getInstance(project).commitDocument(editor.getDocument());
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }

    @Override
    public @NotNull Priority getPriority() {
        return Priority.TOP;
    }
}
