package headless;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import specman.EditorContext;
import specman.EditorScope;
import specman.Specman;
import specman.StandaloneSpecmanHost;
import specman.ops.buttons.CreateSimpleStepOpButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that multiple {@link Specman} instances can coexist in the same JVM without cross-talk
 * between their editor contexts, undo histories, modified notifications, and embedded menu setups.
 */
@ExtendWith(HeadlessExtension.class)
public class MultiInstanceSpecmanTest {

  /**
   * Instantiates two separate Specman editors simultaneously, loads different diagrams into each,
   * interleaves edits and undo/redo operations across both, and verifies that each editor keeps its
   * own diagram tree, undo manager, and modified state completely isolated.
   */
  @Test
  public void testTwoEditorsMaintainIsolatedStateAndUndoHistory() throws Exception {
    List<Boolean> modifiedEventsA = new ArrayList<>();
    List<Boolean> modifiedEventsB = new ArrayList<>();

    SpecmanFT editorA = new SpecmanFT(embeddedHostTracking(modifiedEventsA));
    SpecmanFT editorB = new SpecmanFT(embeddedHostTracking(modifiedEventsB));
    try {
      assertNotEquals(editorA.instanceId(), editorB.instanceId());
      assertTrue(editorA.isEmbedded());
      assertTrue(editorB.isEmbedded());

      editorA.diagrammLaden(new File("doc/goodmorning.nsd"));
      editorB.diagrammLaden(new File("doc/anagramms.nsd"));

      int initialStepsA = editorA.listAllSteps().size();
      int initialStepsB = editorB.listAllSteps().size();
      assertTrue(initialStepsA > 0);
      assertTrue(initialStepsB > 0);
      assertFalse(editorA.hasUnsavedChanges());
      assertFalse(editorB.hasUnsavedChanges());

      try (EditorScope scope = EditorContext.use(editorA)) {
        assertSame(editorA, Specman.editor());
        editorA.click(CreateSimpleStepOpButton.class);
      }

      assertEquals(initialStepsA + 1, editorA.listAllSteps().size());
      assertEquals(initialStepsB, editorB.listAllSteps().size());
      assertTrue(editorA.hasUnsavedChanges());
      assertFalse(editorB.hasUnsavedChanges());
      assertEquals(List.of(true), modifiedEventsA);
      assertTrue(modifiedEventsB.isEmpty());

      try (EditorScope scope = EditorContext.use(editorB)) {
        assertSame(editorB, Specman.editor());
        editorB.click(CreateSimpleStepOpButton.class);
        editorB.click(CreateSimpleStepOpButton.class);
      }

      assertEquals(initialStepsA + 1, editorA.listAllSteps().size());
      assertEquals(initialStepsB + 2, editorB.listAllSteps().size());
      assertEquals(List.of(true), modifiedEventsB);

      editorA.getUndoManager().undo();
      assertEquals(initialStepsA, editorA.listAllSteps().size());
      assertEquals(initialStepsB + 2, editorB.listAllSteps().size());
      assertFalse(editorA.hasUnsavedChanges());
      assertTrue(editorB.hasUnsavedChanges());
      assertEquals(List.of(true, false), modifiedEventsA);

      editorB.getUndoManager().undo();
      assertEquals(initialStepsB + 1, editorB.listAllSteps().size());
      assertTrue(editorB.hasUnsavedChanges());

      editorA.getUndoManager().redo();
      assertEquals(initialStepsA + 1, editorA.listAllSteps().size());
      assertTrue(editorA.hasUnsavedChanges());
    }
    finally {
      editorA.dispose();
      editorB.dispose();
    }
  }

  private static StandaloneSpecmanHost embeddedHostTracking(List<Boolean> modifiedEvents) {
    return new StandaloneSpecmanHost() {
      @Override
      public boolean isEmbedded() {
        return true;
      }

      @Override
      public boolean initializeAutoSaveAndLoad() {
        return false;
      }

      @Override
      public void onModifiedChanged(Specman specman, boolean modified) {
        modifiedEvents.add(modified);
      }
    };
  }

}
