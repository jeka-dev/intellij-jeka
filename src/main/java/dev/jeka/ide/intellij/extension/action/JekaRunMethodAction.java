package dev.jeka.ide.intellij.extension.action;

import com.intellij.execution.Location;
import com.intellij.execution.PsiLocation;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.DataKey;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiIdentifier;
import com.intellij.psi.PsiMethod;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.engine.ConfigurationRunner;
import dev.jeka.ide.intellij.engine.ModulePathInfo;
import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.kotlin.psi.KtNamedFunction;

import java.util.List;

public class JekaRunMethodAction extends AnAction {

    private final boolean debug;

    private final boolean allChildren;

    private JekaRunMethodAction(String name, boolean debug, boolean allChildren) {
        super(name, name,
                debug ? AllIcons.Actions.StartDebugger : AllIcons.RunConfigurations.TestState.Run);
        this.debug = debug;
        this.allChildren = allChildren;
    }

    public static JekaRunMethodAction of(boolean debug, boolean allChildren) {
        String name = name(debug, allChildren);
        return new JekaRunMethodAction(name, debug, allChildren);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        run(event.getProject(), event.getDataContext());
    }

    public void run(Project project, DataContext dataContext) {
        ApplicationManager.getApplication().runReadAction(() -> {
            CallContext callContext = getCallContext(project, dataContext, allChildren);
            ConfigurationRunner.run(callContext.getModule(), null, callContext.cmd(), debug);
        });
    }

    static CallContext getCallContext(Project project, DataContext dataContext, boolean callAllChildren) {
        PsiLocation<PsiElement> location = (PsiLocation<PsiElement>) dataContext.getData(Location.DATA_KEY);
        final String methodName;
        final String className;
        final String childBasePath;
        final Module methodModule;
        final Module realModule;

        // Call within the editor
        if (location != null) {
            if (location.getPsiElement() instanceof PsiIdentifier) {
                PsiMethod psiMethod = (PsiMethod) location.getPsiElement().getParent();
                methodName = psiMethod.getName();
                className =  psiMethod.getContainingClass().getName();

                // Handle kotlin
            } else if (location.getPsiElement().getParent() instanceof KtNamedFunction) {
                KtNamedFunction ktNamedFunction = (KtNamedFunction) location.getPsiElement().getParent();
                methodName = ktNamedFunction.getName();
                className = ktNamedFunction.getContainingKtFile().getClasses()[0].getName();
            } else {
                throw new IllegalStateException("Type of action data " + location.getPsiElement() + " not handled.");
            }
            methodModule = ModuleHelper.getModule(project, dataContext);
            childBasePath = null; // todo compute from tree
            realModule = methodModule;

        // Call within the tool-windows tree
        } else {
            MethodInfo methodInfo = MethodInfo.KEY.getData(dataContext);
            if (methodInfo == null) {
                throw new IllegalStateException("Can not find reference to Psi method");
            }
            methodName = methodInfo.getMethodName();
            className = methodInfo.qualifiedClassName;
            methodModule = methodInfo.getModule();
            ModulePathInfo modulePathInfo = methodInfo.modulePathInfo;
            if (modulePathInfo.isStandAlone() || callAllChildren) {
                realModule = methodInfo.getModule();
                childBasePath = null;
            } else {
                realModule = ModuleHelper.getModuleHavingRootDir(project, modulePathInfo.getParentAbsPath());
                childBasePath = modulePathInfo.getChildRelativePath();
            }
        }


        boolean multiModule = ModuleManager.getInstance(project).getModules().length > 1;
        List<PsiClass> psiClasses = PsiClassHelper.findLocalKBeanClasses(methodModule);
        boolean hasManyLocalKBeans = psiClasses.size() > 1;



        return new CallContext(realModule, className, methodName, multiModule, hasManyLocalKBeans, childBasePath);
    }

    @Value
    public static class MethodInfo {

        public static final DataKey<MethodInfo> KEY = DataKey.create(MethodInfo.class.getName());

        Module module;

        String qualifiedClassName;

        String beanName;

        String methodName;

        ModulePathInfo modulePathInfo;

    }

    @Value
    static class CallContext {

        Module module;

        String className;

        String methodName;

        boolean multiModule;

        boolean multiLocalBeans;

        String childBasePath;

        String cmd() {
            String result = JkExternalToolApi.getBeanName(className) + ": " + methodName;
            if (!JkUtilsString.isBlank(childBasePath)) {
                result += " --child-base=" + childBasePath;
            }
            return result;
        }

        String toConfigName() {
            String beanName = JkExternalToolApi.getBeanName(className);
            String prefix = multiModule ? "[" + module.getName() + "] " : "";
            String suffix = multiLocalBeans ? beanName + "#" : "";
            return prefix + suffix + methodName;
        }
    }

    static String name(boolean debug, boolean allChildren) {
        String result = debug ? "Debug " : "Run ";
        result = result + " method";
        if (allChildren) {
            result = result + " all-children";
        }
        return result;
    }
}
