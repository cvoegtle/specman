package specman.intellij;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import specman.cli.CLIException;
import specman.cli.SanitizeCLO;
import specman.model.v002.io.SanitizeResult;

import java.io.File;

/**
 * Context-menu action that runs Specman's model sanitizer ({@link SanitizeCLO#sanitize(File)})
 * on a local {@code .nsd} file, refreshes IntelliJ's VFS, and reports the result as a balloon.
 */
public final class SanitizeNsdFileAction extends AnAction implements DumbAware {

  private static final String NOTIFICATION_GROUP_ID = "Specman";

  public SanitizeNsdFileAction() {
    super("Sanitize Specman File", "Validate and renumber steps and step links", NsdFileType.INSTANCE.getIcon());
  }

  @Override
  public @NotNull ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.BGT;
  }

  @Override
  public void update(@NotNull AnActionEvent e) {
    VirtualFile file = e.getData(CommonDataKeys.VIRTUAL_FILE);
    boolean visible = e.getProject() != null
        && file != null
        && !file.isDirectory()
        && file.isInLocalFileSystem()
        && NsdFileType.EXTENSION.equalsIgnoreCase(file.getExtension());
    e.getPresentation().setEnabledAndVisible(visible);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    VirtualFile virtualFile = e.getData(CommonDataKeys.VIRTUAL_FILE);
    if (project == null || virtualFile == null) {
      return;
    }

    saveOpenEditors(project, virtualFile);

    File ioFile = new File(virtualFile.getPath());
    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      try {
        SanitizeResult result = SanitizeCLO.sanitize(ioFile);
        VfsUtil.markDirtyAndRefresh(false, false, false, virtualFile);
        String summary = formatSummary(virtualFile.getName(), result);
        notify(project, summary, NotificationType.INFORMATION);
      }
      catch (CLIException ex) {
        notify(project, "Sanitize failed for '" + virtualFile.getName() + "': " + ex.getMessage(), NotificationType.ERROR);
      }
      catch (Exception ex) {
        notify(project, "Unexpected error while sanitizing '" + virtualFile.getName() + "': " + ex.getMessage(), NotificationType.ERROR);
      }
    });
  }

  private static void saveOpenEditors(Project project, VirtualFile virtualFile) {
    FileDocumentManager docManager = FileDocumentManager.getInstance();
    Document doc = docManager.getCachedDocument(virtualFile);
    if (doc != null && docManager.isDocumentUnsaved(doc)) {
      docManager.saveDocument(doc);
    }
    for (FileEditor editor : FileEditorManager.getInstance(project).getEditors(virtualFile)) {
      if (editor instanceof SpecmanFileEditor specmanEditor && specmanEditor.isModified()) {
        specmanEditor.saveToDisk();
      }
    }
  }

  private static String formatSummary(String fileName, SanitizeResult result) {
    if (!result.hasChanges()) {
      return "'" + fileName + "' is valid — no changes needed.";
    }
    return "Sanitized '" + fileName + "' ("
        + result.stepNumberChanges.size() + " step numbers, "
        + result.steplinkUpdates.size() + " step links, "
        + result.plainTextUpdates + " plain texts updated).";
  }

  private static void notify(Project project, String message, NotificationType type) {
    NotificationGroupManager.getInstance()
        .getNotificationGroup(NOTIFICATION_GROUP_ID)
        .createNotification("Specman", message, type)
        .notify(project);
  }

}
