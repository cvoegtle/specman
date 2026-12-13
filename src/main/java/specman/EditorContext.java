package specman;

import javax.swing.JComponent;
import javax.swing.JPopupMenu;
import javax.swing.RootPaneContainer;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tracks the active {@link EditorI} instance so multiple {@link Specman} editors can coexist
 * inside the same JVM (e.g. multiple tabs in an IDE plugin) without changing static one-liner
 * APIs such as {@code UDBL}, {@code ChangeSet}, and {@code TextInit}.
 * <p>
 * Programmatic entry points enter an explicit thread-local scope via {@link #use(EditorI)}.
 * Interactive Swing events resolve their owning editor automatically through a lightweight
 * {@link AWTEventListener} that runs before component listeners.
 */
public final class EditorContext {

  public static final String OWNER_KEY = "specman.editor.owner";

  private static final long TRACKED_EVENT_MASK =
      AWTEvent.MOUSE_EVENT_MASK
          | AWTEvent.MOUSE_MOTION_EVENT_MASK
          | AWTEvent.MOUSE_WHEEL_EVENT_MASK
          | AWTEvent.KEY_EVENT_MASK
          | AWTEvent.FOCUS_EVENT_MASK;

  private static final ThreadLocal<Deque<EditorI>> SCOPED = ThreadLocal.withInitial(ArrayDeque::new);
  private static final AtomicBoolean EVENT_LISTENER_INSTALLED = new AtomicBoolean(false);
  private static volatile EditorI activeEditor;

  private EditorContext() {
  }

  public static EditorI current() {
    Deque<EditorI> stack = SCOPED.get();
    if (!stack.isEmpty()) {
      return stack.peek();
    }
    return activeEditor;
  }

  public static EditorScope use(EditorI editor) {
    if (editor == null) {
      return () -> {
      };
    }
    Deque<EditorI> stack = SCOPED.get();
    stack.push(editor);
    return () -> {
      if (!stack.isEmpty()) {
        stack.pop();
      }
    };
  }

  public static void setActive(EditorI editor) {
    activeEditor = editor;
    installEventListenerIfNeeded();
  }

  public static void clearIfActive(EditorI editor) {
    if (activeEditor == editor) {
      activeEditor = null;
    }
  }

  /** Associates a dialog or popup window with the editor that opened it so events inside it resolve back to that editor. */
  public static void tagWindow(Window window, EditorI owner) {
    if (window instanceof RootPaneContainer container && owner != null) {
      container.getRootPane().putClientProperty(OWNER_KEY, owner);
    }
  }

  /** Walks up the Swing component and popup invoker hierarchy to find the owning {@link EditorI}, or null if none. */
  public static EditorI resolveFrom(Object source) {
    if (!(source instanceof Component)) {
      return null;
    }
    Component current = (Component) source;
    while (current != null) {
      if (current instanceof EditorI editor) {
        return editor;
      }
      if (current instanceof JComponent jc) {
        Object tagged = jc.getClientProperty(OWNER_KEY);
        if (tagged instanceof EditorI editor) {
          return editor;
        }
      }
      if (current instanceof RootPaneContainer container && container.getRootPane() != null) {
        Object tagged = container.getRootPane().getClientProperty(OWNER_KEY);
        if (tagged instanceof EditorI editor) {
          return editor;
        }
      }
      if (current instanceof JPopupMenu popup) {
        current = popup.getInvoker();
      }
      else {
        current = current.getParent();
      }
    }
    return null;
  }

  private static void installEventListenerIfNeeded() {
    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    if (EVENT_LISTENER_INSTALLED.compareAndSet(false, true)) {
      AWTEventListener listener = event -> {
        EditorI resolved = resolveFrom(event.getSource());
        if (resolved != null) {
          activeEditor = resolved;
        }
      };
      Toolkit.getDefaultToolkit().addAWTEventListener(listener, TRACKED_EVENT_MASK);
    }
  }

}
