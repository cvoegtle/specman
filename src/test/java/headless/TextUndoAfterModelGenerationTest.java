package headless;

import net.atlanticbb.tantlinger.ui.text.actions.HTMLBlockAction;
import net.atlanticbb.tantlinger.ui.text.actions.HTMLInlineAction;
import net.atlanticbb.tantlinger.ui.text.actions.HTMLTextEditAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import specman.editarea.TextEditArea;
import specman.ops.CopyStepOp;
import specman.undo.manager.UndoRecording;
import specman.view.EinfacherSchrittView;

import java.awt.event.ActionEvent;

import static headless.HeadlessExtension.specman;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that serializing a step or diagram model (as performed by auto-save, copy step, or
 * copy table under {@code pauseUndo()}) does not mutate live {@link TextEditArea} documents and
 * therefore keeps pending Swing document edits cleanly undoable.
 */
@ExtendWith(HeadlessExtension.class)
class TextUndoAfterModelGenerationTest {

  /** Formatting text as bold creates a Swing compound edit with element edits; copying the step
   * afterwards must not corrupt the document element tree before undo runs. */
  @Test
  void testUndoInlineFormattingAfterCopyStep() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("<p>Hello world foo bar</p>");
    specman.getUndoManager().discardAllEdits();
    specman.focus(step);

    text.select(7, 12);
    performAction(new HTMLInlineAction(HTMLInlineAction.BOLD), text);
    assertTrue(text.getText().contains("<b>world</b>"));

    new CopyStepOp(step).run();

    specman.undo();
    assertFalse(text.getText().contains("<b>"));
    assertEquals("Hello world foo bar", text.getPlainText());
  }

  /** Converting paragraphs to a bullet list followed by an auto-save-style paused model generation
   * must leave both the selection and the undo stack intact. */
  @Test
  void testUndoBlockFormattingAfterPausedModelGeneration() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("<p>Line 1</p><p>Line 2</p><p>Line 3</p>");
    specman.getUndoManager().discardAllEdits();
    specman.focus(step);

    text.select(1, text.getDocument().getLength());
    performAction(new HTMLBlockAction(HTMLBlockAction.UL), text);
    assertTrue(text.getText().contains("<ul>"));

    try (UndoRecording ur = specman.pauseUndo()) {
      step.generiereModel(true);
    }

    specman.undo();
    assertFalse(text.getText().contains("<ul>"));
    assertTrue(text.getPlainText().contains("Line 1"));
    assertTrue(text.getPlainText().contains("Line 3"));
  }

  private static void performAction(HTMLTextEditAction action, TextEditArea text) {
    action.putContextValue(HTMLTextEditAction.EDITOR, text);
    action.actionPerformed(new ActionEvent(text, ActionEvent.ACTION_PERFORMED, ""));
  }
}
