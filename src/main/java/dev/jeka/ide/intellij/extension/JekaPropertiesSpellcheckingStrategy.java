package dev.jeka.ide.intellij.extension;

import com.intellij.psi.PsiElement;
import com.intellij.spellchecker.tokenizer.SpellcheckingStrategy;
import com.intellij.spellchecker.tokenizer.Tokenizer;
import dev.jeka.core.tool.JkConstants;
import org.jetbrains.annotations.NotNull;

public class JekaPropertiesSpellcheckingStrategy extends SpellcheckingStrategy {

    @Override
    public @NotNull Tokenizer<?> getTokenizer(PsiElement element) {
        if (JkConstants.PROPERTIES_FILE.equals(element.getContainingFile().getName())) {
            return EMPTY_TOKENIZER;
        }
        return super.getTokenizer(element);
    }
}
