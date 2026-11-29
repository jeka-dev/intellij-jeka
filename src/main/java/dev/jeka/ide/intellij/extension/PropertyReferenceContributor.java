package dev.jeka.ide.intellij.extension;


import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.psi.*;
import com.intellij.util.ProcessingContext;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.common.PsiHelper;
import dev.jeka.ide.intellij.extension.autocompletion.JekaPropertiesContributor;
import org.jetbrains.annotations.NotNull;

/**
 * Provides navigation
 */
public class PropertyReferenceContributor extends PsiReferenceContributor {

    @Override
    public void registerReferenceProviders(@NotNull PsiReferenceRegistrar registrar) {
        registrar.registerReferenceProvider(JekaPropertiesContributor.JEKA_PROPERTY_FILE_PATTERN,
                new MyPsiReferenceProvider());
    }

    private static class MyPsiReferenceProvider extends PsiReferenceProvider {

        @NotNull
        @Override
        public PsiReference[] getReferencesByElement(
                @NotNull PsiElement element,
                final @NotNull ProcessingContext context) {

            if (!PsiHelper.isPropertyKey(element)) {
                return PsiReference.EMPTY_ARRAY;
            }

            //PsiElement valueElement = parentElement.getLastChild();

            String key = element.getText();
            if (key.startsWith("@") || key.startsWith("_@")) {

                PsiFile psiFile = element.getContainingFile();
                Module module = ModuleUtil.findModuleForFile(psiFile);
                return new PsiReference[] {new KBeanReference(element, element, module)};
            }
            return PsiReference.EMPTY_ARRAY;
        }

    }

    private static class KBeanReference extends PsiReferenceBase<PsiElement> {

        final Module module;

        final PsiElement keyElement;

        KBeanReference(@NotNull PsiElement element, PsiElement keyElement, Module module) {
            super(element);
            this.module = module;
            this.keyElement = keyElement;
            this.mySoft = false;
        }

        @Override
        public PsiElement resolve() {
            if (module == null) {
                return null;
            }
            String key = keyElement.getText();
            if (key.contains(".")) {
                String sanitizedKey = JkUtilsString.substringAfterFirst(key, "@");
                String beanName = JkUtilsString.substringBeforeFirst(sanitizedKey, ".");
                String fieldName = JkUtilsString.substringAfterFirst(key, ".");
                PsiClass psiClass = PsiClassHelper.getKBeanPsiClass(module, beanName);
                if (psiClass == null) {
                    return null;
                }
                return PsiClassHelper.getKBeanPsiFieldSetBy(psiClass, fieldName);
            }
            String beanName = key.substring(1);
            return PsiClassHelper.getKBeanPsiClass(module, beanName);
        }
    }
}
