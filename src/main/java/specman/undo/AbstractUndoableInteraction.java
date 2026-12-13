package specman.undo;

import specman.EditException;
import specman.EditorContext;
import specman.EditorI;
import specman.EditorScope;
import specman.undo.manager.UndoRecording;
import static specman.Specman.editor;

import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.UndoableEdit;

abstract public class AbstractUndoableInteraction implements UndoableEdit {

	private final EditorI owner = editor();

	@Override
	public boolean canUndo() {
		return true;
	}

	@Override
	public boolean canRedo() {
		return true;
	}

	@Override
	public void die() {}

	@Override
	public boolean addEdit(UndoableEdit anEdit) {
		return false;
	}

	@Override
	public boolean replaceEdit(UndoableEdit anEdit) {
		return false;
	}

	@Override
	public boolean isSignificant() {
		return true;
	}

	@Override
	public String getPresentationName() {
		return null;
	}

	@Override
	public String getUndoPresentationName() {
		return null;
	}

	@Override
	public String getRedoPresentationName() {
		return null;
	}

	@Override public final void undo() throws CannotUndoException {
		EditorI targetEditor = owner != null ? owner : editor();
		try (EditorScope scope = EditorContext.use(targetEditor);
		     UndoRecording ur = targetEditor.pauseUndo()) {
			undoEdit();
		}
		catch(EditException ex) {
			targetEditor.showError(ex);
			throw new CannotUndoException();
		}
	}

	@Override public final void redo() throws CannotRedoException {
		EditorI targetEditor = owner != null ? owner : editor();
		try (EditorScope scope = EditorContext.use(targetEditor);
		     UndoRecording ur = targetEditor.pauseUndo()) {
			redoEdit();
		}
		catch(EditException ex) {
			targetEditor.showError(ex);
			throw new CannotRedoException();
		}
	}

	protected abstract void undoEdit() throws EditException;

	protected abstract void redoEdit() throws EditException;
}
