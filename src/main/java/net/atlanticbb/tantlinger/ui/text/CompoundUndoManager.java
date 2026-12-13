package net.atlanticbb.tantlinger.ui.text;

import net.atlanticbb.tantlinger.i18n.I18n;
import specman.EditorI;
import specman.Specman;
import specman.graphics.IconReader;
import specman.graphics.SpecmanIcons;

import javax.swing.Action;
import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import javax.swing.text.TextAction;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.Serial;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import static common.UiInputConventions.menuShortcut;
import static common.UiInputConventions.redoKeyStroke;

public class CompoundUndoManager implements UndoableEditListener {
  private static final I18n i18n = I18n.getInstance("net.atlanticbb.tantlinger.ui.text");
  public static Action UNDO = new UndoAction(null);
  public static Action REDO = new RedoAction(null);

  private static final Map<Document, CompoundUndoManager> REGISTRY =
      Collections.synchronizedMap(new WeakHashMap<>());
  private static volatile UndoManager centralUndoer;

  private final UndoManager undoer;
  private final WeakReference<Document> document;
  private final Runnable onUndoStateChanged;
  private CompoundEdit compoundEdit;

  public static void setCentralUndoManager(UndoManager centralUndoManager) {
    centralUndoer = centralUndoManager;
  }

  public static Action createUndoAction(UndoManager undoManager) {
    return new UndoAction(undoManager);
  }

  public static Action createRedoAction(UndoManager undoManager) {
    return new RedoAction(undoManager);
  }

  public static boolean isUndoAction(Action action) {
    return action instanceof UndoAction;
  }

  public static boolean isRedoAction(Action action) {
    return action instanceof RedoAction;
  }

  protected static void registerDocument(Document doc, CompoundUndoManager lst, UndoManager um) {
    if (doc != null) {
      REGISTRY.put(doc, lst);
    }
  }

  public static void unregisterDocument(Document doc) {
    if (doc != null) {
      REGISTRY.remove(doc);
    }
  }

  public static UndoManager getUndoManagerForDocument(Document doc) {
    if (doc != null) {
      CompoundUndoManager entry = REGISTRY.get(doc);
      if (entry != null) {
        return entry.undoer;
      }
    }
    EditorI active = Specman.editor();
    if (active != null && active.getUndoManager() != null) {
      return active.getUndoManager();
    }
    return centralUndoer;
  }

  public static void beginCompoundEdit(Document doc) {
    CompoundUndoManager entry = doc != null ? REGISTRY.get(doc) : null;
    if (entry != null) {
      entry.beginCompoundEdit();
    }
  }

  public static void endCompoundEdit(Document doc) {
    CompoundUndoManager entry = doc != null ? REGISTRY.get(doc) : null;
    if (entry != null) {
      entry.endCompoundEdit();
    }
  }

  public static void updateUndo(Document doc) {
    CompoundUndoManager entry = doc != null ? REGISTRY.get(doc) : null;
    if (entry != null && entry.onUndoStateChanged != null) {
      entry.onUndoStateChanged.run();
    }
    UndoManager um = getUndoManagerForDocument(doc);
    if (um != null) {
      UNDO.setEnabled(um.canUndo());
      REDO.setEnabled(um.canRedo());
    }
  }

  /** Brings the enabled state of {@link #UNDO} and {@link #REDO} in line with the central undo
   * manager, for changes of its stack which don't originate from a text document, e.g. tag moves. */
  public static void updateCentralUndo() {
    EditorI active = Specman.editor();
    UndoManager um = active != null && active.getUndoManager() != null ? active.getUndoManager() : centralUndoer;
    if (um != null) {
      UNDO.setEnabled(um.canUndo());
      REDO.setEnabled(um.canRedo());
    }
  }

  public static void discardAllEdits(Document doc) {
    UndoManager um = getUndoManagerForDocument(doc);
    if (um != null) {
      um.discardAllEdits();
      updateUndo(doc);
    }
  }

  public CompoundUndoManager(Document doc, UndoManager um) {
    this(doc, um, null);
  }

  public CompoundUndoManager(Document doc, UndoManager um, Runnable onUndoStateChanged) {
    this.compoundEdit = null;
    this.undoer = um;
    this.document = new WeakReference<>(doc);
    this.onUndoStateChanged = onUndoStateChanged;
    registerDocument(doc, this, this.undoer);
  }

  public CompoundUndoManager(Document doc) {
    this(doc, new UndoManager(), null);
  }

  @Override
  public void undoableEditHappened(UndoableEditEvent evt) {
    UndoableEdit edit = evt.getEdit();
    if (this.compoundEdit != null) {
      this.compoundEdit.addEdit(edit);
    }
    else {
      this.undoer.addEdit(edit);
      updateUndo(this.document.get());
    }
  }

  protected void beginCompoundEdit() {
    this.compoundEdit = new CompoundEdit();
  }

  protected void endCompoundEdit() {
    if (this.compoundEdit != null) {
      this.compoundEdit.end();
      this.undoer.addEdit(this.compoundEdit);
      updateUndo(this.document.get());
    }
    this.compoundEdit = null;
  }

  static class RedoAction extends TextAction {
    @Serial private static final long serialVersionUID = 1L;
    private final UndoManager boundUndoManager;

    public RedoAction(UndoManager boundUndoManager) {
      super(CompoundUndoManager.i18n.str("redo"));
      this.boundUndoManager = boundUndoManager;
      this.putValue("SmallIcon", IconReader.readSvgIcon(SpecmanIcons.REDO, SpecmanIcons.SIZE_SMALL));
      this.putValue("LARGE_ICON", IconReader.readSvgIcon(SpecmanIcons.REDO, SpecmanIcons.SIZE_TOOLBAR));
      this.putValue("MnemonicKey", (int) CompoundUndoManager.i18n.mnem("redo"));
      this.setEnabled(false);
      this.putValue(Action.ACCELERATOR_KEY, redoKeyStroke());
      this.putValue("ShortDescription", this.getValue("Name"));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
      Document doc = null;
      JTextComponent textComponent = this.getTextComponent(e);
      if (textComponent != null) {
        doc = textComponent.getDocument();
      }
      UndoManager um = boundUndoManager != null ? boundUndoManager : CompoundUndoManager.getUndoManagerForDocument(doc);
      if (um != null) {
        try {
          um.redo();
          CompoundUndoManager.updateUndo(doc);
        }
        catch (CannotRedoException | CannotUndoException ex) {
          System.out.println("Unable to redo: " + ex);
          ex.printStackTrace();
        }
      }
    }
  }

  static class UndoAction extends TextAction {
    @Serial private static final long serialVersionUID = 1L;
    private final UndoManager boundUndoManager;

    public UndoAction(UndoManager boundUndoManager) {
      super(CompoundUndoManager.i18n.str("undo"));
      this.boundUndoManager = boundUndoManager;
      this.putValue("SmallIcon", IconReader.readSvgIcon(SpecmanIcons.UNDO, SpecmanIcons.SIZE_SMALL));
      this.putValue("LARGE_ICON", IconReader.readSvgIcon(SpecmanIcons.UNDO, SpecmanIcons.SIZE_TOOLBAR));
      this.putValue("MnemonicKey", (int) CompoundUndoManager.i18n.mnem("undo"));
      this.setEnabled(false);
      this.putValue(Action.ACCELERATOR_KEY, menuShortcut(KeyEvent.VK_Z));
      this.putValue("ShortDescription", this.getValue("Name"));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
      Document doc = null;
      JTextComponent textComponent = this.getTextComponent(e);
      if (textComponent != null) {
        doc = textComponent.getDocument();
      }
      UndoManager um = boundUndoManager != null ? boundUndoManager : CompoundUndoManager.getUndoManagerForDocument(doc);
      if (um != null) {
        try {
          um.undo();
          CompoundUndoManager.updateUndo(doc);
        }
        catch (CannotUndoException ex) {
          System.out.println("Unable to undo: " + ex);
          ex.printStackTrace();
        }
      }
    }
  }
}
