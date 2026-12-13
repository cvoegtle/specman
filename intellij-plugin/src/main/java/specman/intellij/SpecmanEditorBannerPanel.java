package specman.intellij;

import com.intellij.ui.EditorNotificationPanel;

/**
 * Top notification banner shown inside {@link SpecmanFileEditor} for external disk conflicts
 * or parse errors (for example, after an AI agent or text edit writes invalid V2 syntax).
 */
final class SpecmanEditorBannerPanel extends EditorNotificationPanel {

  private SpecmanEditorBannerPanel(Status status, String message) {
    super(status);
    setText(message);
  }

  static SpecmanEditorBannerPanel externalChangeConflict(String fileName, Runnable onReload, Runnable onKeepMine) {
    SpecmanEditorBannerPanel panel = new SpecmanEditorBannerPanel(
        Status.Warning,
        "'" + fileName + "' was modified on disk while this visual editor has unsaved changes.");
    panel.createActionLabel("Reload from Disk", onReload);
    panel.createActionLabel("Keep Visual Changes", onKeepMine);
    return panel;
  }

  static SpecmanEditorBannerPanel parseError(String message, Runnable onSwitchToText, Runnable onRetry) {
    SpecmanEditorBannerPanel panel = new SpecmanEditorBannerPanel(
        Status.Error,
        "Cannot parse Specman diagram: " + message);
    panel.createActionLabel("Switch to Text Tab", onSwitchToText);
    panel.createActionLabel("Retry", onRetry);
    return panel;
  }

}
