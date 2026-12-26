package specman;

import common.ThemedFileChoosers;

import java.awt.Component;
import java.awt.Window;
import java.io.File;

/**
 * Abstraction for environment-specific capabilities so {@link Specman} can run both as a
 * standalone desktop application ({@link StandaloneSpecmanHost}) and embedded inside an IDE
 * such as IntelliJ IDEA.
 */
public interface SpecmanHost {

  /** Whether Specman is embedded inside a host application (e.g. an IDE editor tab) rather than owning a top-level window. */
  boolean isEmbedded();

  /** Window to use as modal owner for dialogs opened by Specman; may be null in headless mode. */
  Window dialogOwner(Specman specman);

  /** Called when the document title changes (used by standalone to update the JFrame title bar). */
  void onTitleChanged(Specman specman, String title);

  /** Called whenever the unsaved-changes state transitions between clean and modified. */
  void onModifiedChanged(Specman specman, boolean modified);

  /** Called whenever the editor's undo stack changes (edit, undo, redo, save, or discard). */
  default void onUndoStackChanged(Specman specman) {
  }

  /** Shows a non-modal notification to the user. {@code detailMessage} may be null. */
  void showToast(Specman specman, String briefMessage, String detailMessage);

  /** Shows an informational message to the user (modal dialog in standalone, balloon notification in IDE). */
  void showMessage(Specman specman, String message);

  /** Opens a Specman link referring to another file (new JVM process in standalone, or another tab in an IDE). */
  void openLinkInOtherEditor(Specman specman, String link);

  /** Opens a web or mail URI using the system browser or IDE browser integration. */
  void openInBrowser(Specman specman, String address);

  /** Shows a file-open dialog (native IDE chooser when embedded, themed JFileChooser otherwise). */
  default File chooseOpenFile(Component parent, String title, File initialDirectory, File suggestedFile,
                              boolean acceptAllFilter, String filterDescription, String... extensions) {
    return ThemedFileChoosers.showOpenDialog(parent, title, initialDirectory, suggestedFile,
        acceptAllFilter, filterDescription, extensions);
  }

  /** Shows a file-save dialog (native IDE chooser when embedded, themed JFileChooser otherwise). */
  default File chooseSaveFile(Component parent, String title, File initialDirectory, File suggestedFile,
                              boolean acceptAllFilter, String filterDescription, String... extensions) {
    return ThemedFileChoosers.showSaveDialog(parent, title, initialDirectory, suggestedFile,
        acceptAllFilter, filterDescription, extensions);
  }

  /** Called immediately after the diagram file has been written to disk (e.g. to refresh an IDE's VFS). */
  void onFileSaved(File file);

  /**
   * Performs the layout nudge required by Swing FormLayout after structural diagram changes
   * and invokes {@code restoreAndShow} asynchronously on the EDT. Standalone nudges the JFrame
   * (unless maximized); an embedded host must never resize the host IDE's top-level window.
   */
  void nudgeLayoutAfterStructuralChange(Specman specman, Runnable restoreAndShow);

  /** Whether {@code .wrk} auto-save / auto-load timers should be active for this host. */
  default boolean initializeAutoSaveAndLoad() {
    return true;
  }

  /** Lets the user opt into or out of {@code .wrk} working-copy sync from the toolbar in embedded hosts. */
  default void setWorkingCopyAutoSyncEnabled(boolean enabled) {
  }

}
