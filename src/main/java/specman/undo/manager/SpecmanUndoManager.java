package specman.undo.manager;

import org.apache.commons.lang.StringUtils;
import specman.EditorContext;
import specman.EditorScope;
import specman.Specman;

import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;
import java.util.Stack;

import static specman.undo.manager.UndoRecordingMode.Composing;
import static specman.undo.manager.UndoRecordingMode.ComposingWhilePaused;

/** Derivation of a Swing undo manager for the following tasks:
 * <ul>
 *   <li>It displays an asterisk in the current Specman title bar as an indicator for unsaved changes
 *   if there are any undoable edits recorded.</li>
 *   <li>It allows pausing undo recording. Especially during undo and redo operations, the recording is
 *   paused (see {@link specman.undo.AbstractUndoableInteraction}).</li>
 *   <li>It allows to summarize multiple edits into composite undos for complex operations.</i>
 * </ul>
 * The manager's recording mode is organized as a stack in case it is changed multiple times within a
 * call chain. It behaves a bit like a simple transaction manager. */
public class SpecmanUndoManager extends UndoManager {
    private static final String UNSAVED_CHANGES_INDICATOR = "*";

    private final Specman specman;
    private final Stack<UndoRecordingMode> recordingMode = new Stack<>();
    private UndoableEdit lastUndoneOrRedone;
    private UndoableComposition recordingComposition;
    /** Set when a model was restored from an auto-save working copy. In that case the file
     * on disk still holds the older pre-crash state, so the model must be treated as modified
     * even though the undo stack is empty (all edits were discarded after loading the working
     * copy). Will be cleared by {@link #discardAllEdits()} when the user saves the model. */
    private boolean unsavedWorkingCopy = false;
    private boolean modified = false;
    private UndoableEdit savedAtEdit = null;
    private boolean savePointReachable = true;

    public SpecmanUndoManager(Specman specman) {
        this.specman = specman;
        recordingMode.push(UndoRecordingMode.Normal);
    }

    @Override
    public synchronized boolean addEdit(UndoableEdit anEdit) {
        switch(recordingMode.peek()) {
            case Normal:
                boolean success = super.addEdit(anEdit);
                if (success) {
                    if (savedAtEdit != null && !edits.contains(savedAtEdit)) {
                        savePointReachable = false;
                    }
                    undoStackChanged();
                }
                return success;
            case Composing:
                recordingComposition.add(anEdit);
                break;
        }
        return true;
    }


    @Override
    public boolean replaceEdit(UndoableEdit anEdit) {
        return super.replaceEdit(anEdit);
    }

    @Override
    public synchronized void discardAllEdits() {
        super.discardAllEdits();
        savedAtEdit = null;
        savePointReachable = true;
        unsavedWorkingCopy = false;
        undoStackChanged();
    }

    /** Marks the current undo position as saved without discarding undo/redo history. */
    public synchronized void markSaved() {
        savedAtEdit = editToBeUndone();
        savePointReachable = true;
        unsavedWorkingCopy = false;
        undoStackChanged();
    }

    @Override
    public void undo() throws CannotUndoException {
        try (EditorScope scope = EditorContext.use(specman)) {
            UndoableEdit edit = editToBeUndone();
            hideFeedbackOfPreviousUndoRedo();
            super.undo();
            lastUndoneOrRedone = edit;
            undoStackChanged();
        }
    }

    @Override
    public void redo() throws CannotRedoException {
        try (EditorScope scope = EditorContext.use(specman)) {
            UndoableEdit edit = editToBeRedone();
            hideFeedbackOfPreviousUndoRedo();
            super.redo();
            lastUndoneOrRedone = edit;
            undoStackChanged();
        }
    }

    /** The undo and redo actions of the text editors are shared by the whole diagram and only enabled
     * while there is something to undo or redo. Their state is otherwise only updated when a text
     * editor gains the focus or a text is edited, so edits of any other kind would leave them stale. */
    private void undoStackChanged() {
        updateUnsavedChangesIndicatorInTitleBar();
        specman.updateShefUndoActions();
        specman.onUndoStackChanged();
    }

    private void hideFeedbackOfPreviousUndoRedo() {
        if (lastUndoneOrRedone instanceof UndoRedoFeedbackHider) {
            ((UndoRedoFeedbackHider) lastUndoneOrRedone).hideFeedback();
        }
        lastUndoneOrRedone = null;
    }

    private void updateUnsavedChangesIndicatorInTitleBar() {
        boolean nowModified = unsavedWorkingCopy || !savePointReachable || editToBeUndone() != savedAtEdit;
        boolean changed = nowModified != modified;
        modified = nowModified;
        String currentTitle = specman.getTitle();
        if (nowModified) {
            if (!currentTitle.startsWith(UNSAVED_CHANGES_INDICATOR)) {
                specman.setTitle(UNSAVED_CHANGES_INDICATOR + currentTitle);
            }
        } else {
            if (currentTitle.startsWith(UNSAVED_CHANGES_INDICATOR)) {
                specman.setTitle(StringUtils.removeStart(currentTitle, UNSAVED_CHANGES_INDICATOR));
            }
        }
        if (changed) {
            specman.onModifiedStateChanged(nowModified);
        }
    }

    /** Undoes the last edit and drops it, so that it can't be redone - for an operation the user cancelled
     * right after it started, which should leave no trace in the history. */
    public synchronized void undoAndForget() {
        try (EditorScope scope = EditorContext.use(specman)) {
            UndoableEdit edit = editToBeUndone();
            undo();
            trimEdits(edits.indexOf(edit), edits.size() - 1);
            if (savedAtEdit != null && !edits.contains(savedAtEdit)) {
                savePointReachable = false;
            }
            undoStackChanged();
        }
    }

    public void pushRecordingMode(UndoRecordingMode mode) {
        UndoRecordingMode currentMode = recordingMode.peek();
        if (currentMode == UndoRecordingMode.Paused && mode == Composing) {
            mode = ComposingWhilePaused;
        }
        if (mode == Composing && recordingComposition == null) {
            recordingComposition = new UndoableComposition();
        }
        recordingMode.push(mode);
    }

    public void popRecordingMode() {
        UndoRecordingMode lastMode = recordingMode.pop();
        if (lastMode == Composing && !recordingMode.contains(Composing)) {
            addEdit(recordingComposition);
            recordingComposition = null;
        }
    }

    public boolean hasUnsavedChanges() {
        return modified;
    }

    public void markAsUnsavedWorkingCopy() {
        unsavedWorkingCopy = true;
        updateUnsavedChangesIndicatorInTitleBar();
    }
}