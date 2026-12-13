package specman.ops;

import specman.EditorContext;
import specman.EditorScope;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.util.HashSet;
import java.util.Set;

public class KeyboardSpecmanOp extends AbstractSpecmanOp {

  private final Set<Integer> pressedKeys = new HashSet<>();
  private KeyEventDispatcher dispatcher;

  public KeyboardSpecmanOp(SpecmanOpContext context) {
    super(context);
  }

  public boolean isKeyPressed(int keyCode) {
    return pressedKeys.contains(keyCode);
  }

  public void register() {
    if (dispatcher != null) {
      return;
    }
    dispatcher = e -> {
      if (!belongsToThisEditor(e)) {
        return false;
      }
      trackPressedKeys(e);
      return handleScrollKeys(e);
    };
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher);
  }

  public void unregister() {
    if (dispatcher != null) {
      KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher);
      dispatcher = null;
    }
    pressedKeys.clear();
  }

  private boolean belongsToThisEditor(KeyEvent e) {
    if (!(context instanceof Component editorComponent)) {
      return true;
    }
    if (!GraphicsEnvironment.isHeadless() && !editorComponent.isShowing()) {
      return false;
    }
    Object source = e.getSource();
    if (source instanceof Component sourceComponent
        && SwingUtilities.isDescendingFrom(sourceComponent, editorComponent)) {
      return true;
    }
    Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    return focusOwner != null && SwingUtilities.isDescendingFrom(focusOwner, editorComponent);
  }

  /**
   * Maintains a set of currently held-down key codes. This is needed by drag-and-drop logic
   * in {@link specman.draganddrop.DraggingLogic} to detect modifier keys (e.g. Ctrl) that
   * are held during a drag operation, since standard Swing mouse events do not reliably
   * carry key state across all platforms.
   */
  private void trackPressedKeys(KeyEvent e) {
    if (e.getID() == KeyEvent.KEY_PRESSED) {
      pressedKeys.add(e.getKeyCode());
    }
    else if (e.getID() == KeyEvent.KEY_RELEASED) {
      pressedKeys.remove(e.getKeyCode());
    }
  }

  /**
   * Handles Page Up / Page Down keys for the main diagram scroll pane. Without this,
   * those keys only work when the scroll pane itself has focus. Since focus usually
   * sits inside a text edit area within the diagram, the scroll pane never receives
   * these events through normal Swing focus routing — so we intercept them here
   * whenever focus is inside this Specman editor.
   */
  private boolean handleScrollKeys(KeyEvent e) {
    if (e.getID() != KeyEvent.KEY_PRESSED) {
      return false;
    }
    if (e.getKeyCode() == KeyEvent.VK_PAGE_DOWN) {
      try (EditorScope scope = EditorContext.use(context)) {
        scrollBy(+1);
      }
      return true;
    }
    if (e.getKeyCode() == KeyEvent.VK_PAGE_UP) {
      try (EditorScope scope = EditorContext.use(context)) {
        scrollBy(-1);
      }
      return true;
    }
    return false;
  }

}
