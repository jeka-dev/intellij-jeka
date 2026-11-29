package dev.jeka.ide.intellij.common.model;

import com.intellij.pom.Navigatable;
import com.intellij.psi.PsiElement;
import lombok.RequiredArgsConstructor;

import java.util.function.Supplier;

/*
 * Avoid EDT slow operation by delaying smatPointer.getElement
 */
@RequiredArgsConstructor
public class NavigableSupplier implements Navigatable {

    private final Supplier<PsiElement> supplier;

    @Override
    public void navigate(boolean requestFocus) {
        Navigatable navigatable = (Navigatable) supplier.get();
        navigatable.navigate(requestFocus);
    }

    @Override
    public boolean canNavigate() {
        Navigatable navigatable = (Navigatable) supplier.get();
        return navigatable.canNavigate();
    }

    @Override
    public boolean canNavigateToSource() {
        Navigatable navigatable = (Navigatable) supplier.get();
        return navigatable.canNavigateToSource();
    }


}
