package specman.undo.manager;

import net.atlanticbb.tantlinger.shef.HTMLEditorPane;
import org.junit.jupiter.api.Test;
import specman.EditorContext;
import specman.EditorScope;
import specman.Specman;
import specman.SpecmanHost;
import specman.menubar.SpecmanMenuBar;
import specman.ops.SpecmanOpContext;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static specman.i18n.Messages.i18n;

class SpecmanUndoManagerSavePointTest {

  @Test
  void markSavedClearsModifiedWhilePreservingUndoAndRedo() throws Exception {
    AtomicInteger undoStackNotifications = new AtomicInteger();
    Specman specman = new Specman(null, null, new RecordingHost(true, undoStackNotifications));
    try (EditorScope scope = EditorContext.use(specman)) {
      SpecmanUndoManager undoManager = specman.getUndoManager();
      assertFalse(undoManager.hasUnsavedChanges());

      undoManager.addEdit(new DummyEdit("first"));
      assertTrue(undoManager.hasUnsavedChanges());
      assertTrue(undoManager.canUndo());
      int afterFirstEdit = undoStackNotifications.get();
      assertTrue(afterFirstEdit > 0);

      undoManager.markSaved();
      assertFalse(undoManager.hasUnsavedChanges());
      assertTrue(undoManager.canUndo());

      // Undoing past the save point marks the document as modified again.
      undoManager.undo();
      assertTrue(undoManager.hasUnsavedChanges());
      assertTrue(undoManager.canRedo());

      // Redoing back to the save point clears modified again.
      undoManager.redo();
      assertFalse(undoManager.hasUnsavedChanges());

      // Making a new edit after undoing past the save point invalidates the old save point.
      undoManager.undo();
      assertTrue(undoManager.hasUnsavedChanges());
      undoManager.addEdit(new DummyEdit("branch"));
      assertTrue(undoManager.hasUnsavedChanges());
      assertTrue(undoStackNotifications.get() > afterFirstEdit);
    }
    finally {
      specman.dispose();
    }
  }

  @Test
  void savingEmbeddedPreservesUndoWhileStandaloneDiscardsEdits() throws Exception {
    File embeddedFile = Files.createTempFile("specman-embedded-save", ".nsd").toFile();
    File standaloneFile = Files.createTempFile("specman-standalone-save", ".nsd").toFile();
    try {
      String sample = Files.readString(new File("doc/goodmorning.nsd").toPath(), StandardCharsets.UTF_8);
      Files.writeString(embeddedFile.toPath(), sample, StandardCharsets.UTF_8);
      Files.writeString(standaloneFile.toPath(), sample, StandardCharsets.UTF_8);

      Specman embedded = new Specman(null, null, new RecordingHost(true, new AtomicInteger()));
      try (EditorScope scope = EditorContext.use(embedded)) {
        embedded.reloadFromDisk(embeddedFile);
        embedded.getUndoManager().addEdit(new DummyEdit("edit"));
        assertTrue(embedded.hasUnsavedChanges());

        embedded.diagrammSpeichern(false);
        assertFalse(embedded.hasUnsavedChanges());
        assertTrue(embedded.getUndoManager().canUndo(), "Embedded save must preserve undo stack");
      }
      finally {
        embedded.dispose();
      }

      Specman standalone = new Specman(null, null, new RecordingHost(false, new AtomicInteger()));
      try (EditorScope scope = EditorContext.use(standalone)) {
        standalone.reloadFromDisk(standaloneFile);
        standalone.getUndoManager().addEdit(new DummyEdit("edit"));
        assertTrue(standalone.hasUnsavedChanges());

        standalone.diagrammSpeichern(false);
        assertFalse(standalone.hasUnsavedChanges());
        assertFalse(standalone.getUndoManager().canUndo(), "Standalone save must keep discarding undo stack");
      }
      finally {
        standalone.dispose();
      }
    }
    finally {
      embeddedFile.delete();
      standaloneFile.delete();
    }
  }

  @Test
  void embeddedModeHidesSaveMenuItemsAndFileToolbarGroup() throws Exception {
    SpecmanMenuBar embeddedMenu = createMenuBar(true);
    SpecmanMenuBar standaloneMenu = createMenuBar(false);

    assertNull(findMenuItem(embeddedMenu.getMenu(0), i18n(SpecmanMenuBar.SAVE_ITEM)));
    assertNull(findMenuItem(embeddedMenu.getMenu(0), i18n(SpecmanMenuBar.SAVE_AS_ITEM)));
    assertNotNull(findMenuItem(standaloneMenu.getMenu(0), i18n(SpecmanMenuBar.SAVE_ITEM)));
    assertNotNull(findMenuItem(standaloneMenu.getMenu(0), i18n(SpecmanMenuBar.SAVE_AS_ITEM)));

    Specman embedded = new Specman(null, null, new RecordingHost(true, new AtomicInteger()));
    Specman standalone = new Specman(null, null, new RecordingHost(false, new AtomicInteger()));
    try {
      assertFalse(containsNamedComponent(embedded, "toolbar.save"));
      assertTrue(containsNamedComponent(standalone, "toolbar.save"));
    }
    finally {
      embedded.dispose();
      standalone.dispose();
    }
  }

  private static SpecmanMenuBar createMenuBar(boolean embedded) {
    SpecmanOpContext context = (SpecmanOpContext) Proxy.newProxyInstance(
        SpecmanOpContext.class.getClassLoader(),
        new Class<?>[] {SpecmanOpContext.class},
        (proxy, method, args) -> {
          if ("isEmbedded".equals(method.getName())) {
            return embedded;
          }
          Class<?> returnType = method.getReturnType();
          if (returnType == boolean.class) {
            return false;
          }
          if (returnType == int.class) {
            return 0;
          }
          return null;
        });
    return new SpecmanMenuBar(context, new HTMLEditorPane(new UndoManager()));
  }

  private static JMenuItem findMenuItem(JMenu menu, String text) {
    for (int i = 0; i < menu.getItemCount(); i++) {
      JMenuItem item = menu.getItem(i);
      if (item != null && text.equals(item.getText())) {
        return item;
      }
    }
    return null;
  }

  private static boolean containsNamedComponent(Container root, String name) {
    for (Component child : collectAll(root)) {
      if (name.equals(child.getName())) {
        return true;
      }
    }
    return false;
  }

  private static List<Component> collectAll(Container root) {
    List<Component> all = new ArrayList<>();
    for (Component child : root.getComponents()) {
      all.add(child);
      if (child instanceof Container container) {
        all.addAll(collectAll(container));
      }
    }
    return all;
  }

  private static final class DummyEdit extends AbstractUndoableEdit {
    private final String name;

    private DummyEdit(String name) {
      this.name = name;
    }

    @Override
    public String getPresentationName() {
      return name;
    }
  }

  private static final class RecordingHost implements SpecmanHost {
    private final boolean embedded;
    private final AtomicInteger undoStackNotifications;

    private RecordingHost(boolean embedded, AtomicInteger undoStackNotifications) {
      this.embedded = embedded;
      this.undoStackNotifications = undoStackNotifications;
    }

    @Override
    public boolean isEmbedded() {
      return embedded;
    }

    @Override
    public Window dialogOwner(Specman specman) {
      return null;
    }

    @Override
    public void onTitleChanged(Specman specman, String title) {
    }

    @Override
    public void onModifiedChanged(Specman specman, boolean modified) {
    }

    @Override
    public void onUndoStackChanged(Specman specman) {
      undoStackNotifications.incrementAndGet();
    }

    @Override
    public void showToast(Specman specman, String briefMessage, String detailMessage) {
    }

    @Override
    public void showMessage(Specman specman, String message) {
    }

    @Override
    public void openLinkInOtherEditor(Specman specman, String link) {
    }

    @Override
    public void openInBrowser(Specman specman, String address) {
    }

    @Override
    public void onFileSaved(File file) {
    }

    @Override
    public void nudgeLayoutAfterStructuralChange(Specman specman, Runnable restoreAndShow) {
      restoreAndShow.run();
    }

    @Override
    public boolean initializeAutoSaveAndLoad() {
      return false;
    }
  }
}
