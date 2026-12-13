package specman;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Window;
import java.io.File;
import java.io.IOException;
import java.net.URI;

/**
 * Default {@link SpecmanHost} for the standalone Specman desktop application.
 */
public class StandaloneSpecmanHost implements SpecmanHost {

  @Override
  public boolean isEmbedded() {
    return false;
  }

  @Override
  public Window dialogOwner(Specman specman) {
    Frame frame = specman.getFrame();
    if (frame != null) {
      return frame;
    }
    return SwingUtilities.getWindowAncestor(specman);
  }

  @Override
  public void onTitleChanged(Specman specman, String title) {
    Frame frame = specman.getFrame();
    if (frame != null) {
      frame.setTitle(title);
    }
  }

  @Override
  public void onModifiedChanged(Specman specman, boolean modified) {
    // Standalone visualizes modified state via the "*" prefix in the window title.
  }

  @Override
  public void showToast(Specman specman, String briefMessage, String detailMessage) {
    Frame frame = specman.getFrame();
    if (frame != null) {
      SwingUtilities.invokeLater(() -> ToastNotification.show(frame, briefMessage, detailMessage));
    }
  }

  @Override
  public void showMessage(Specman specman, String message) {
    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(specman, message));
  }

  @Override
  public void openLinkInOtherEditor(Specman specman, String link) {
    try {
      SpecmanInstanceStarter.ofRunningInstance().start(link);
    }
    catch (IOException e) {
      specman.fehler("msg.hyperlink.instance.failed", e.getMessage());
    }
  }

  @Override
  public void openInBrowser(Specman specman, String address) {
    try {
      Desktop.getDesktop().browse(URI.create(address));
    }
    catch (IOException | IllegalArgumentException | UnsupportedOperationException e) {
      specman.fehler("msg.hyperlink.browser.failed", address);
    }
  }

  @Override
  public void onFileSaved(File file) {
    // Nothing to synchronize outside the OS file system.
  }

  @Override
  public void nudgeLayoutAfterStructuralChange(Specman specman, Runnable restoreAndShow) {
    Container window = specman.getWindowOrRootPane();
    Dimension size = window.getSize();
    boolean nudgeWindow = !isWindowMaximized(specman);
    if (nudgeWindow) {
      window.setSize(size.width + 1, size.height);
    }
    SwingUtilities.invokeLater(() -> {
      if (nudgeWindow) {
        window.setSize(size.width, size.height);
      }
      restoreAndShow.run();
    });
  }

  private static boolean isWindowMaximized(Specman specman) {
    Frame frame = specman.getFrame();
    return frame != null && (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
  }

}
