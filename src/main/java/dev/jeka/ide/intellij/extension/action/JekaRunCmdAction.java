package dev.jeka.ide.intellij.extension.action;

import com.intellij.execution.Location;
import com.intellij.execution.PsiLocation;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.DataKey;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiElement;
import dev.jeka.core.api.system.JkProperties;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiHelper;
import dev.jeka.ide.intellij.engine.ConfigurationRunner;
import dev.jeka.ide.intellij.engine.ModulePathInfo;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;


public class JekaRunCmdAction extends AnAction {

    public static final JekaRunCmdAction RUN_JEKA_INSTANCE = new JekaRunCmdAction(false);

    public static final JekaRunCmdAction DEBUG_JEKA_INSTANCE = new JekaRunCmdAction(true);

    private final boolean debug;

    private JekaRunCmdAction(boolean debug) {
        super((debug ? "Debug" : "Run") +   " Command",
                (debug ? "Debug" : "Run") +   " Command",
                debug ? AllIcons.Actions.StartDebugger : AllIcons.RunConfigurations.TestState.Run);
        this.debug = debug;
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        run(event.getProject(), event.getDataContext());
    }

    public void run(Project project, DataContext dataContext) {
        CmdInfo data = getCmdInfo(dataContext);
        String cmd = data.getInterpolatedCommand();
        Module module = data.getModule();


        ModulePathInfo modulePathInfo = dataContext.getData(ModulePathInfo.KEY);
        if (modulePathInfo != null) {
            module = ModuleHelper.getModuleHavingRootDir(project, modulePathInfo.getParentAbsPath());
            cmd = cmd + " --child-base=" + modulePathInfo.getChildRelativePath();
        }

        ConfigurationRunner.run(module, null, cmd, debug);
    }

    @Value
    public static class CmdInfo {

        public static final DataKey<CmdInfo> KEY = DataKey.create(CmdInfo.class.getName());

        String name;

        String command;

        Module module;

        public String getInterpolatedCommand() {
            Path baseDir = ModuleHelper.getModuleDirPath(module);
            JkProperties props = JkExternalToolApi.getProperties(baseDir);
            return props.get(JkExternalToolApi.CMD_PREFIX_PROP + name);
        }
    }

    static CmdInfo getCmdInfo(DataContext dataContext) {
        CmdInfo data = CmdInfo.KEY.getData(dataContext);
        if (data != null) {
            return data;
        }
        PsiLocation<PsiElement> location = (PsiLocation<PsiElement>) dataContext.getData(Location.DATA_KEY);
        if (PsiHelper.isPropertyKey(location.getPsiElement())) {
            PsiElement namePsiEl = location.getPsiElement();
            PsiElement equals = namePsiEl.getNextSibling();
            String value = equals.getNextSibling().getText();
            String name = namePsiEl.getText().trim().substring(JkExternalToolApi.CMD_PREFIX_PROP.length());
            return new CmdInfo(name, value, location.getModule());
        }
        throw new IllegalStateException("Can not find info from PsiElement " + location.getPsiElement());
    }
}
