package specman.intellij;

import com.intellij.ide.BrowserUtil;
import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.fileChooser.FileSaverDialog;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileWrapper;
import com.intellij.openapi.wm.WindowManager;
import specman.Specman;
import specman.SpecmanHost;
import specman.link.LinkAliases;
import specman.link.LinkLocation;
import specman.link.SpecmanLink;
import specman.link.SpecmanLink.Reference;
import specman.link.suggester.FileSuggester;

import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Window;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@link SpecmanHost} implementation that bridges an embedded {@link Specman} editor instance
 * with IntelliJ Platform services (notifications, VFS refresh, cross-tab link navigation, and
 * non-intrusive layout refresh).
 */
final class IntelliJSpecmanHost implements SpecmanHost {

  private static final String NOTIFICATION_GROUP_ID = "Specman";

  private final Project project;
  private final Consumer<Boolean> modifiedListener;
  private final Consumer<File> savedListener;
  private final Runnable editListener;
  private volatile boolean workingCopyAutoSyncEnabled = false;

  IntelliJSpecmanHost(Project project, Consumer<Boolean> modifiedListener, Consumer<File> savedListener) {
    this(project, modifiedListener, savedListener, () -> {
    });
  }

  IntelliJSpecmanHost(Project project, Consumer<Boolean> modifiedListener, Consumer<File> savedListener,
                      Runnable editListener) {
    this.project = project;
    this.modifiedListener = modifiedListener;
    this.savedListener = savedListener;
    this.editListener = editListener != null ? editListener : () -> {
    };
  }

  @Override
  public boolean isEmbedded() {
    return true;
  }

  @Override
  public Window dialogOwner(Specman specman) {
    Window ancestor = SwingUtilities.getWindowAncestor(specman);
    if (ancestor != null) {
      return ancestor;
    }
    return WindowManager.getInstance().getFrame(project);
  }

  @Override
  public void onTitleChanged(Specman specman, String title) {
    // IntelliJ manages editor tab titles based on the VirtualFile name.
  }

  @Override
  public void onModifiedChanged(Specman specman, boolean modified) {
    modifiedListener.accept(modified);
  }

  @Override
  public void onUndoStackChanged(Specman specman) {
    editListener.run();
  }

  @Override
  public void showToast(Specman specman, String briefMessage, String detailMessage) {
    Notification notification = NotificationGroupManager.getInstance()
        .getNotificationGroup(NOTIFICATION_GROUP_ID)
        .createNotification("Specman", briefMessage, NotificationType.INFORMATION);
    if (detailMessage != null && !detailMessage.isBlank()) {
      notification.addAction(NotificationAction.createSimple("Details",
          () -> Messages.showInfoMessage(project, detailMessage, "Specman")));
    }
    notification.notify(project);
  }

  @Override
  public void showMessage(Specman specman, String message) {
    showToast(specman, message, null);
  }

  @Override
  public void openLinkInOtherEditor(Specman specman, String link) {
    Reference reference = SpecmanLink.parseOrNull(link);
    if (reference == null) {
      showToast(specman, "Invalid Specman link: " + link, null);
      return;
    }
    File targetFile = resolveTargetFile(specman, reference);
    if (targetFile == null) {
      return;
    }
    if (!targetFile.isFile()) {
      showToast(specman, "Linked Specman file not found: " + targetFile.getPath(), null);
      return;
    }
    VirtualFile targetVirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(targetFile);
    if (targetVirtualFile == null) {
      showToast(specman, "Could not open linked file in IntelliJ: " + targetFile.getPath(), null);
      return;
    }
    ApplicationManager.getApplication().invokeLater(() -> {
      FileEditorManager manager = FileEditorManager.getInstance(project);
      List<FileEditor> opened = manager.openFile(targetVirtualFile);
      manager.setSelectedEditor(targetVirtualFile, SpecmanFileEditorProvider.EDITOR_TYPE_ID);
      if (reference.hasStep()) {
        for (FileEditor editor : opened) {
          if (editor instanceof SpecmanFileEditor specmanEditor) {
            specmanEditor.navigateToStepId(reference.stepId());
            break;
          }
        }
      }
    });
  }

  @Override
  public void openInBrowser(Specman specman, String address) {
    BrowserUtil.browse(address);
  }

  @Override
  public File chooseOpenFile(Component parent, String title, File initialDirectory, File suggestedFile,
                             boolean acceptAllFilter, String filterDescription, String... extensions) {
    FileChooserDescriptor descriptor = new FileChooserDescriptor(true, false, false, false, false, false);
    if (title != null && !title.isBlank()) {
      descriptor.setTitle(title);
    }
    if (extensions != null && extensions.length > 0) {
      String label = (filterDescription != null && !filterDescription.isBlank())
          ? filterDescription
          : String.join(", ", extensions);
      descriptor.withExtensionFilter(label, extensions);
    }
    VirtualFile toSelect = resolveInitialVirtualFile(suggestedFile, initialDirectory);
    VirtualFile chosen = FileChooser.chooseFile(descriptor, parent, project, toSelect);
    return chosen != null ? new File(chosen.getPath()) : null;
  }

  @Override
  public File chooseSaveFile(Component parent, String title, File initialDirectory, File suggestedFile,
                             boolean acceptAllFilter, String filterDescription, String... extensions) {
    String effectiveTitle = (title != null && !title.isBlank()) ? title : "Save File";
    String effectiveDescription = (filterDescription != null && !filterDescription.isBlank())
        ? filterDescription
        : "";
    FileSaverDescriptor descriptor = (extensions != null && extensions.length > 0)
        ? new FileSaverDescriptor(effectiveTitle, effectiveDescription, extensions)
        : new FileSaverDescriptor(effectiveTitle, effectiveDescription);
    FileSaverDialog dialog = FileChooserFactory.getInstance().createSaveFileDialog(descriptor, project);
    Path baseDir = resolveSaveBaseDir(suggestedFile, initialDirectory);
    String fileName = suggestedFile != null ? suggestedFile.getName() : null;
    VirtualFileWrapper wrapper = dialog.save(baseDir, fileName);
    return wrapper != null ? wrapper.getFile() : null;
  }

  private VirtualFile resolveInitialVirtualFile(File suggestedFile, File initialDirectory) {
    LocalFileSystem lfs = LocalFileSystem.getInstance();
    if (suggestedFile != null && suggestedFile.exists()) {
      return lfs.refreshAndFindFileByIoFile(suggestedFile);
    }
    if (initialDirectory != null && !".".equals(initialDirectory.getPath()) && initialDirectory.exists()) {
      return lfs.refreshAndFindFileByIoFile(initialDirectory);
    }
    String basePath = project.getBasePath();
    if (basePath != null) {
      return lfs.refreshAndFindFileByPath(basePath);
    }
    return null;
  }

  private Path resolveSaveBaseDir(File suggestedFile, File initialDirectory) {
    if (suggestedFile != null && suggestedFile.getParentFile() != null && suggestedFile.getParentFile().exists()) {
      return suggestedFile.getParentFile().toPath();
    }
    if (initialDirectory != null && !".".equals(initialDirectory.getPath()) && initialDirectory.exists()) {
      return initialDirectory.toPath();
    }
    String basePath = project.getBasePath();
    return basePath != null ? Path.of(basePath) : null;
  }

  @Override
  public void onFileSaved(File file) {
    if (file != null) {
      savedListener.accept(file);
      VfsUtil.markDirtyAndRefresh(true, false, false, file);
    }
  }

  @Override
  public void nudgeLayoutAfterStructuralChange(Specman specman, Runnable restoreAndShow) {
    // Never resize IntelliJ's top-level IdeFrame; nudge only the embedded scroll pane instead.
    JScrollPane scrollPane = specman.getScrollPane();
    Dimension size = scrollPane != null ? scrollPane.getSize() : null;
    boolean canNudge = size != null && size.width > 1 && size.height > 1;
    if (canNudge) {
      scrollPane.setSize(size.width + 1, size.height);
      scrollPane.doLayout();
    }
    SwingUtilities.invokeLater(() -> {
      if (canNudge) {
        scrollPane.setSize(size.width, size.height);
        scrollPane.revalidate();
      }
      restoreAndShow.run();
    });
  }

  @Override
  public boolean initializeAutoSaveAndLoad() {
    return workingCopyAutoSyncEnabled;
  }

  @Override
  public void setWorkingCopyAutoSyncEnabled(boolean enabled) {
    workingCopyAutoSyncEnabled = enabled;
  }

  private File resolveTargetFile(Specman specman, Reference reference) {
    File baseDir = LinkLocation.baseDirectoryOf(specman.getDiagrammDatei());
    File known = reference.location().resolve(baseDir);
    if (known != null || !reference.hasAlias()) {
      return known;
    }
    File suggested = new FileSuggester(LinkAliases.entries()).suggest(reference.alias());
    File chosen = specman.chooseFileForAlias(reference.alias(), suggested);
    if (chosen != null) {
      LinkAliases.assign(chosen, reference.alias());
    }
    return chosen;
  }

}
