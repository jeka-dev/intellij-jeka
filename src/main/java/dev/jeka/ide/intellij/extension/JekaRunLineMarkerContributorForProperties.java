package dev.jeka.ide.intellij.extension;

import com.intellij.execution.lineMarker.RunLineMarkerContributor;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.PsiHelper;
import dev.jeka.ide.intellij.extension.action.JekaRunCmdAction;
import dev.jeka.ide.intellij.extension.action.JekaRunCmdParamAction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class JekaRunLineMarkerContributorForProperties extends RunLineMarkerContributor {

    @Nullable
    @Override
    public Info getInfo(@NotNull PsiElement psiEl) {
        PsiFile psiFile = psiEl.getContainingFile();
        if (!psiFile.getName().equals(JkConstants.PROPERTIES_FILE)) {
            return null;
        }
        if (! PsiHelper.isPropertyKey(psiEl)) {
            return null;
        }
        String keyName = psiEl.getText();
        if (keyName == null) {
            return null;
        }
        if (!keyName.startsWith(JkExternalToolApi.CMD_PREFIX_PROP)
                || keyName.startsWith(JkExternalToolApi.CMD_APPEND_SUFFIX_PROP)) {
            return null;
        }
        final AnAction[] actions = new AnAction[] {
                JekaRunCmdAction.RUN_JEKA_INSTANCE,
                JekaRunCmdAction.DEBUG_JEKA_INSTANCE,
                JekaRunCmdParamAction.RUN_JEKA_INSTANCE,
                JekaRunCmdParamAction.DEBUG_JEKA_INSTANCE,
        };
        Function<PsiElement, String> tooltipProvider = el -> "Run '" + el.getText() + "' as Jeka command";
        return new Info(AllIcons.Actions.Execute, actions, tooltipProvider);
    }



}
