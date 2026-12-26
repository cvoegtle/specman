package specman.intellij;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.ControlFlowException;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileDocumentManagerListener;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileEditorManagerListener;
import com.intellij.openapi.fileEditor.FileEditorState;
import com.intellij.openapi.fileEditor.TextEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.util.messages.MessageBusConnection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import specman.EditorContext;
import specman.EditorScope;
import specman.Specman;
import specman.ops.AutoSaveOp;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Full-featured IntelliJ {@link FileEditor} embedding a {@link Specman} visual diagram editor
 * for a single {@code .nsd} {@link VirtualFile}.
 * <p>
 * Follows IntelliJ's auto-save convention: changes are persisted automatically after a short
 * debounce delay, on tab switch ({@link #deselectNotify()}), on IDE Save All, and on tab close,
 * while preserving the diagram's Undo/Redo stack across saves via save-point tracking.
 */
public final class SpecmanFileEditor extends UserDataHolderBase implements FileEditor {

  private static final Logger LOG = Logger.getInstance(SpecmanFileEditor.class);
  private static final AtomicBoolean MESSAGES_INITIALIZED = new AtomicBoolean(false);
  private static final int AUTO_SAVE_DEBOUNCE_MS = 1500;

  private final Project project;
  private final VirtualFile virtualFile;
  private final File ioFile;
  private final JPanel rootPanel = new JPanel(new BorderLayout());
  private final PropertyChangeSupport propertyChangeSupport = new PropertyChangeSupport(this);
  private final AtomicBoolean savingSelf = new AtomicBoolean(false);
  private final AtomicBoolean loading = new AtomicBoolean(false);
  private final Timer autoSaveTimer;

  private Specman specmanEditor;
  private JComponent currentBanner;
  private boolean modified = false;
  private boolean initialLoadComplete = false;
  private volatile boolean loadSucceeded = false;
  private volatile byte[] lastKnownDiskSha256;
  private String pendingStepId;

  public SpecmanFileEditor(@NotNull Project project, @NotNull VirtualFile virtualFile) {
    this.project = project;
    this.virtualFile = virtualFile;
    this.ioFile = new File(virtualFile.getPath());
    this.autoSaveTimer = new Timer(AUTO_SAVE_DEBOUNCE_MS, e -> saveToDiskIfModified());
    this.autoSaveTimer.setRepeats(false);

    initializeMessagesOnce();
    createSpecmanComponent();
    subscribeToIdeEvents();
    scheduleInitialLoad();
  }

  private static void initializeMessagesOnce() {
    if (MESSAGES_INITIALIZED.compareAndSet(false, true)) {
      specman.i18n.Messages.applyLanguagePreferenceWithoutJvmLocaleChange();
    }
  }

  private void createSpecmanComponent() {
    IntelliJSpecmanHost host = new IntelliJSpecmanHost(
        project,
        this::handleModifiedChanged,
        this::handleSelfFileSaved,
        this::handleUndoStackChanged);
    try {
      specmanEditor = new Specman(null, null, host);
      rootPanel.add(specmanEditor, BorderLayout.CENTER);
    }
    catch (Throwable e) {
      if (e instanceof ControlFlowException) {
        throw (RuntimeException) e;
      }
      LOG.error("Failed to initialize Specman visual editor for " + virtualFile.getPath(), e);
      showBanner(SpecmanEditorBannerPanel.parseError(
          e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(),
          this::switchToTextTab,
          this::reloadFromDisk));
    }
  }

  private void subscribeToIdeEvents() {
    MessageBusConnection connection = project.getMessageBus().connect(this);

    connection.subscribe(FileDocumentManagerListener.TOPIC, new FileDocumentManagerListener() {
      @Override
      public void beforeAllDocumentsSaving() {
        saveToDiskIfModified();
      }
    });

    connection.subscribe(VirtualFileManager.VFS_CHANGES, new BulkFileListener() {
      @Override
      public void after(@NotNull List<? extends @NotNull VFileEvent> events) {
        if (savingSelf.get()) {
          return;
        }
        for (VFileEvent event : events) {
          if (event instanceof VFileContentChangeEvent && virtualFile.equals(event.getFile())) {
            ApplicationManager.getApplication().invokeLater(() -> handleExternalFileChange());
            return;
          }
        }
      }
    });

    connection.subscribe(FileEditorManagerListener.Before.FILE_EDITOR_MANAGER, new FileEditorManagerListener.Before() {
      @Override
      public void beforeFileClosed(@NotNull FileEditorManager source, @NotNull VirtualFile file) {
        if (file.equals(virtualFile)) {
          saveToDiskIfModified();
        }
      }
    });
  }

  private void scheduleInitialLoad() {
    SwingUtilities.invokeLater(() -> {
      reloadFromDisk();
      initialLoadComplete = true;
      if (pendingStepId != null) {
        String stepId = pendingStepId;
        pendingStepId = null;
        navigateToStepId(stepId);
      }
    });
  }

  public void reloadFromDisk() {
    if (specmanEditor == null || !ioFile.isFile()) {
      return;
    }
    autoSaveTimer.stop();
    loading.set(true);
    clearBanner();
    try (EditorScope scope = EditorContext.use(specmanEditor)) {
      specmanEditor.reloadFromDisk(ioFile);
      loadSucceeded = true;
      lastKnownDiskSha256 = sha256OfFile(ioFile);
    }
    catch (Throwable e) {
      if (e instanceof ControlFlowException) {
        throw (RuntimeException) e;
      }
      loadSucceeded = false;
      LOG.warn("Failed to load Specman diagram " + ioFile.getPath(), e);
      String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
      showBanner(SpecmanEditorBannerPanel.parseError(msg, this::switchToTextTab, this::reloadFromDisk));
    }
    finally {
      loading.set(false);
    }
  }

  public void saveToDiskIfModified() {
    autoSaveTimer.stop();
    if (specmanEditor == null || !initialLoadComplete || !loadSucceeded || loading.get() || !isModified()) {
      return;
    }
    saveToDisk();
  }

  public void saveToDisk() {
    if (specmanEditor == null || !loadSucceeded) {
      return;
    }
    autoSaveTimer.stop();
    savingSelf.set(true);
    try (EditorScope scope = EditorContext.use(specmanEditor)) {
      specmanEditor.diagrammSpeichern(false);
    }
    finally {
      savingSelf.set(false);
    }
  }

  public void navigateToStepId(String stepId) {
    if (stepId == null || stepId.isBlank()) {
      return;
    }
    if (!initialLoadComplete) {
      pendingStepId = stepId;
      return;
    }
    if (specmanEditor != null) {
      SwingUtilities.invokeLater(() -> specmanEditor.navigateToStepId(stepId));
    }
  }

  Specman getSpecmanEditorForTest() {
    return specmanEditor;
  }

  private void handleUndoStackChanged() {
    if (loading.get() || !initialLoadComplete || !loadSucceeded || !isModified()) {
      return;
    }
    if (SwingUtilities.isEventDispatchThread()) {
      autoSaveTimer.restart();
    }
    else {
      SwingUtilities.invokeLater(autoSaveTimer::restart);
    }
  }

  private void handleSelfFileSaved(File savedFile) {
    // Capture the written content hash synchronously before any delayed VFS change event arrives.
    lastKnownDiskSha256 = sha256OfFile(ioFile);
    ApplicationManager.getApplication().invokeLater(() -> {
      if (project.isDisposed() || !virtualFile.isValid()) {
        return;
      }
      virtualFile.refresh(false, false);
      FileDocumentManager docManager = FileDocumentManager.getInstance();
      Document cachedDoc = docManager.getCachedDocument(virtualFile);
      if (cachedDoc != null && !docManager.isDocumentUnsaved(cachedDoc)) {
        docManager.reloadFromDisk(cachedDoc);
      }
    });
  }

  void handleExternalFileChange() {
    if (specmanEditor == null || !virtualFile.isValid()) {
      return;
    }
    byte[] currentHash = sha256OfFile(ioFile);
    if (currentHash != null && Arrays.equals(currentHash, lastKnownDiskSha256)) {
      // Ignore delayed VFS echo of our own save.
      return;
    }
    if (!isModified()) {
      reloadFromDisk();
    }
    else {
      showBanner(SpecmanEditorBannerPanel.externalChangeConflict(
          virtualFile.getName(),
          this::reloadFromDisk,
          this::clearBanner));
    }
  }

  private void handleModifiedChanged(boolean nowModified) {
    if (loading.get()) {
      return;
    }
    boolean oldModified = this.modified;
    this.modified = nowModified;
    if (oldModified != nowModified) {
      propertyChangeSupport.firePropertyChange(FileEditor.getPropModified(), oldModified, nowModified);
    }
  }

  private void showBanner(JComponent banner) {
    clearBanner();
    currentBanner = banner;
    rootPanel.add(banner, BorderLayout.NORTH);
    rootPanel.revalidate();
    rootPanel.repaint();
  }

  private void clearBanner() {
    if (currentBanner != null) {
      rootPanel.remove(currentBanner);
      currentBanner = null;
      rootPanel.revalidate();
      rootPanel.repaint();
    }
  }

  private void switchToTextTab() {
    FileEditorManager manager = FileEditorManager.getInstance(project);
    for (FileEditor editor : manager.getEditors(virtualFile)) {
      if (editor instanceof TextEditor) {
        manager.setSelectedEditor(virtualFile, "text-editor");
        return;
      }
    }
  }

  private static byte[] sha256OfFile(File file) {
    if (file == null || !file.isFile()) {
      return null;
    }
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return digest.digest(Files.readAllBytes(file.toPath()));
    }
    catch (IOException | NoSuchAlgorithmException e) {
      return null;
    }
  }

  @Override
  public @NotNull JComponent getComponent() {
    return rootPanel;
  }

  @Override
  public @Nullable JComponent getPreferredFocusedComponent() {
    return specmanEditor != null && specmanEditor.getScrollPane() != null ? specmanEditor.getScrollPane() : rootPanel;
  }

  @Override
  public @NotNull String getName() {
    return "Specman";
  }

  @Override
  public @NotNull VirtualFile getFile() {
    return virtualFile;
  }

  @Override
  public void setState(@NotNull FileEditorState state) {
  }

  @Override
  public boolean isModified() {
    return specmanEditor != null && specmanEditor.hasUnsavedChanges();
  }

  @Override
  public boolean isValid() {
    return virtualFile.isValid();
  }

  @Override
  public void selectNotify() {
    if (specmanEditor != null) {
      EditorContext.setActive(specmanEditor);
    }
    if (!project.isDisposed() && virtualFile.isValid()) {
      FileDocumentManager docManager = FileDocumentManager.getInstance();
      Document cachedDoc = docManager.getCachedDocument(virtualFile);
      if (cachedDoc != null && docManager.isDocumentUnsaved(cachedDoc)) {
        docManager.saveDocument(cachedDoc);
      }
      if (initialLoadComplete && !loading.get()) {
        virtualFile.refresh(true, false);
        handleExternalFileChange();
      }
    }
  }

  @Override
  public void deselectNotify() {
    saveToDiskIfModified();
  }

  @Override
  public void addPropertyChangeListener(@NotNull PropertyChangeListener listener) {
    propertyChangeSupport.addPropertyChangeListener(listener);
  }

  @Override
  public void removePropertyChangeListener(@NotNull PropertyChangeListener listener) {
    propertyChangeSupport.removePropertyChangeListener(listener);
  }

  @Override
  public void dispose() {
    autoSaveTimer.stop();
    saveToDiskIfModified();
    if (specmanEditor != null) {
      if (!specmanEditor.hasUnsavedChanges()) {
        AutoSaveOp.deleteWorkingCopyFor(ioFile);
      }
      specmanEditor.dispose();
      specmanEditor = null;
    }
  }

}
