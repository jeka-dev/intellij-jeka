package dev.jeka.ide.intellij.common;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.Nullable;

/**
 * Balloon notifications of the 'jeka.notifGroup' group, declared in plugin.xml.
 */
public final class JekaNotifications {

    private static final String GROUP_ID = "jeka.notifGroup";

    private JekaNotifications() {
    }

    /**
     * Creates a notification, so that actions can be added before notifying it.
     */
    public static Notification create(String content, NotificationType type) {
        return NotificationGroupManager.getInstance()
                .getNotificationGroup(GROUP_ID)
                .createNotification(content, type);
    }

    public static void notify(@Nullable Project project, String content, NotificationType type) {
        create(content, type).notify(project);
    }

}
