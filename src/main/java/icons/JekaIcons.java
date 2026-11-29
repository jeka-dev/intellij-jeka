package icons;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.util.IconLoader;

import javax.swing.*;

/**
 * @author Jerome Angibaud
 */
public interface JekaIcons {

    Icon JEKA_GROUP_ACTION = IconLoader.getIcon("/icons/run_configuration.svg", JekaIcons.class);

    Icon KBEAN = IconLoader.getIcon("/icons/kbean.svg", JekaIcons.class);

    Icon KBEAN_INIT = IconLoader.getIcon("/icons/kbean-init.svg", JekaIcons.class);

    Icon CMD = IconLoader.getIcon("/icons/cmd.svg", JekaIcons.class);

    Icon BEAN_BOX = IconLoader.getIcon("/icons/managedBean.svg", JekaIcons.class);

    Icon KBEAN_METHOD = AllIcons.Nodes.Method;

    Icon JEKA_PROPERTIES = IconLoader.getIcon("/icons/properties.svg", JekaIcons.class);

    Icon DEPENDENCIES_TXT = IconLoader.getIcon("/icons/dependencies.svg", JekaIcons.class);

    Icon JEKA_SRC_MODULE = IconLoader.getIcon("/icons/jeka-src-module.svg", JekaIcons.class);

    Icon JEKA_SRC_FOLDER = IconLoader.getIcon("/icons/jeka-src-folder.svg", JekaIcons.class);

    Icon STRING_KEY = IconLoader.getIcon("/icons/stringKey.svg", JekaIcons.class);

}
