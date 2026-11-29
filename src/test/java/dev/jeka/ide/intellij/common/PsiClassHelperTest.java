package dev.jeka.ide.intellij.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PsiClassHelperTest  {

    @Test
    void myBean_flagDefaultsToFalse() {
        MyBean bean = new MyBean();
        assertFalse(bean.flag);
    }

    @Test
    void myBean_flagCanBeSetToTrue() {
        MyBean bean = new MyBean();
        bean.flag = true;
        assertTrue(bean.flag);
    }

}
