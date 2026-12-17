package headless.changemode.edit;

import common.UiInputConventions;
import headless.changemode.AbstractChangemodeTest;
import org.junit.jupiter.api.Test;
import specman.ChangeSet;
import specman.editarea.TextEditArea;
import specman.editarea.document.WrappedDocument;
import specman.editarea.document.WrappedElement;
import specman.view.EinfacherSchrittView;

import javax.swing.text.html.CSS;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

import static headless.HeadlessExtension.specman;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static specman.DiagramToolBar.ACCEPT_CHANGES_BUTTON;
import static specman.DiagramToolBar.REJECT_CHANGES_BUTTON;
import static specman.editarea.document.WrappedDocument.VISIBLE_TEXT_START;
import static specman.editarea.document.WrappedDocumentUtil.elementHatDurchgestrichenenText;
import static specman.editarea.document.WrappedDocumentUtil.stepnumberLinkNormalStyleSet;

/**
 * Typing over a text selection in change mode must mark EVERY newly typed character — including the first one —
 * as changed in the active change set. Untracked selected text is marked as deleted instead of removed, while
 * text that was already added in change mode is removed for real.
 */
class TypeOverSelectionTest extends AbstractChangemodeTest {

  private static final ChangeSet BLUE = ChangeSet.ALL.get("blue");
  private static final ChangeSet YELLOW = ChangeSet.ALL.get("yellow");

  @Test
  void typingOverUntrackedSelectionMarksSelectionDeletedAndAllTypedCharsChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, "Hello".length());
    specman.type(text, "Hi");

    assertEquals("HelloHi world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 7, BLUE);
    assertRangeUntracked(text, 7, 13);

    specman.click(ACCEPT_CHANGES_BUTTON);
    assertEquals("Hi world", text.getPlainText());
    assertNoChangeMarkups(text);
  }

  @Test
  void rejectingAfterTypingOverUntrackedSelectionRestoresOriginalText() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, "Hello".length());
    specman.type(text, "Hi");

    specman.click(REJECT_CHANGES_BUTTON);
    assertEquals("Hello world", text.getPlainText());
    assertNoChangeMarkups(text);
  }

  @Test
  void selectingFirstThenEnablingChangeModeAndTypingMarksFirstCharChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    selectModelRange(text, 0, "Hello".length());

    enableChangeMode(BLUE);
    specman.type(text, "Hi");

    assertEquals("HelloHi world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 7, BLUE);
    assertRangeUntracked(text, 7, 13);
  }

  @Test
  void typingOverAllAddedTextMarksFirstAndFollowingCharsChanged() {
    enableChangeMode(BLUE);
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.selectAll();
    specman.type(text, "abc");
    assertEquals("abc", text.getPlainText());
    assertRangeChanged(text, 0, 3, BLUE);

    text.selectAll();
    specman.type(text, "xy");

    assertEquals("xy", text.getPlainText());
    assertRangeChanged(text, 0, 2, BLUE);
  }

  @Test
  void typingOverAddedSelectionAfterUntrackedTextMarksFirstCharChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello-");
    enableChangeMode(BLUE);
    text.setCaretPosition(VISIBLE_TEXT_START + "Hello-".length());
    specman.type(text, "world");
    assertEquals("Hello-world", text.getPlainText());
    assertRangeUntracked(text, 0, 6);
    assertRangeChanged(text, 6, 11, BLUE);

    selectModelRange(text, 6, 11);
    specman.type(text, "there");

    assertEquals("Hello-there", text.getPlainText());
    assertRangeUntracked(text, 0, 6);
    assertRangeChanged(text, 6, 11, BLUE);
  }

  @Test
  void typingOverMixedSelectionMarksUntrackedDeletedRemovesAddedAndMarksTypedChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);
    text.setCaretPosition(VISIBLE_TEXT_START + "Hello ".length());
    specman.type(text, "big ");
    assertEquals("Hello big world", text.getPlainText());

    // Select "lo big wo" (model indices 3..12)
    selectModelRange(text, 3, 12);
    specman.type(text, "XY");

    assertEquals("Hello woXYrld", text.getPlainText());
    assertRangeUntracked(text, 0, 3);     // "Hel"
    assertRangeDeleted(text, 3, 8, BLUE); // "lo wo"
    assertRangeChanged(text, 8, 10, BLUE); // "XY"
    assertRangeUntracked(text, 10, 13);   // "rld"
  }

  @Test
  void typingOverAddedSelectionFromOtherChangeSetMarksInActiveChangeSet() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("abc");
    enableChangeMode(YELLOW);
    text.setCaretPosition(VISIBLE_TEXT_START + 3);
    specman.type(text, "def");
    assertRangeChanged(text, 3, 6, YELLOW);

    specman.selectChangeSet(BLUE);
    selectModelRange(text, 3, 6);
    specman.type(text, "gh");

    assertEquals("abcgh", text.getPlainText());
    assertRangeUntracked(text, 0, 3);
    assertRangeChanged(text, 3, 5, BLUE);
  }

  @Test
  void typingOverSelectionInsideTransparentBackgroundSpanVisiblyPaintsChangemark() {
    // Saved .nsd files wrap untracked runs in <span style="background-color: rgba(255, 255, 255, 0.0)">
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("<b><span style=\"background-color: rgba(255, 255, 255, 0.0)\"><font color=\"#000000\">Read vocabulary</font></span></b>");
    enableChangeMode(YELLOW);

    selectModelRange(text, 0, "Read".length());
    specman.type(text, "Load");

    assertEquals("ReadLoad vocabulary", text.getPlainText());
    assertRangeDeleted(text, 0, 4, YELLOW);
    assertRangeChanged(text, 4, 8, YELLOW);
    assertPaintsColor(text, YELLOW.textColor());

    // Markup round-trip through cleanupText() (as on save) must keep all change marks
    text.cleanupText();
    assertRangeDeleted(text, 0, 4, YELLOW);
    assertRangeChanged(text, 4, 8, YELLOW);
  }

  @Test
  void typingOverSelectionRightBeforeStepnumberLinkMarksAllTypedCharsChanged() {
    EinfacherSchrittView step1 = specman.clickNewSimpleStep();
    EinfacherSchrittView step2 = specman.clickNewSimpleStep();
    TextEditArea text = step2.getFirstEditArea().asTextArea();
    text.setText("see-");
    text.setCaretPosition(VISIBLE_TEXT_START + "see-".length());
    specman.focus(step2);
    specman.choose(specman.doEditStepnumberLink(), step1);
    assertEquals("see-1", text.getPlainText());

    enableChangeMode(BLUE);
    selectModelRange(text, 0, "see-".length());
    specman.type(text, "go-");

    assertEquals("see-go-1", text.getPlainText());
    assertRangeDeleted(text, 0, 4, BLUE);
    assertRangeChanged(text, 4, 7, BLUE);
    WrappedElement linkElement = text.getWrappedDocument().getCharacterElement(text.getWrappedDocument().fromModel(7));
    assertTrue(stepnumberLinkNormalStyleSet(linkElement), "stepnumber link must keep its normal link style");
  }

  @Test
  void typingOverAddedSelectionRightBeforeStepnumberLinkDoesNotMergeIntoLink() {
    EinfacherSchrittView step1 = specman.clickNewSimpleStep();
    EinfacherSchrittView step2 = specman.clickNewSimpleStep();
    TextEditArea text = step2.getFirstEditArea().asTextArea();
    text.setText("");
    specman.focus(step2);
    specman.choose(specman.doEditStepnumberLink(), step1);
    assertEquals("1", text.getPlainText());

    enableChangeMode(BLUE);
    text.setCaretPosition(VISIBLE_TEXT_START);
    specman.type(text, "see-");
    assertEquals("see-1", text.getPlainText());
    assertRangeChanged(text, 0, 4, BLUE);

    selectModelRange(text, 0, 4);
    specman.type(text, "go-");

    assertEquals("go-1", text.getPlainText());
    assertRangeChanged(text, 0, 3, BLUE);
    WrappedElement linkElement = text.getWrappedDocument().getCharacterElement(text.getWrappedDocument().fromModel(3));
    assertTrue(stepnumberLinkNormalStyleSet(linkElement), "stepnumber link must keep its normal link style");
  }

  @Test
  void typingOverRightToLeftSelectionAtEndOfUntrackedTextMarksAllTypedCharsChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);

    text.setCaretPosition(VISIBLE_TEXT_START + "Hello world".length());
    text.moveCaretPosition(VISIBLE_TEXT_START + "Hello ".length());
    specman.type(text, "Specman");

    assertEquals("Hello worldSpecman", text.getPlainText());
    assertRangeUntracked(text, 0, 6);
    assertRangeDeleted(text, 6, 11, BLUE);
    assertRangeChanged(text, 11, 18, BLUE);
  }

  @Test
  void typingSpaceOverRightToLeftSelectionInWordMarksSelectionDeletedAndInsertsChangedSpace() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("HelloWorld");
    enableChangeMode(BLUE);

    // Right-to-left selection of "Hello" puts the caret at offset 0 before typing
    text.setCaretPosition(VISIBLE_TEXT_START + "Hello".length());
    text.moveCaretPosition(VISIBLE_TEXT_START);
    specman.type(text, " ");

    assertEquals("Hello World", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 6, BLUE);
    assertRangeUntracked(text, 6, 11);
  }

  @Test
  void typingOverAlreadyDeletedSelectionMarksAllTypedCharsChangedWithoutStrikethrough() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);
    selectModelRange(text, 0, 5);
    specman.press(step, KeyEvent.VK_DELETE);
    assertRangeDeleted(text, 0, 5, BLUE);

    selectModelRange(text, 0, 5);
    specman.type(text, "Hi");

    assertEquals("HelloHi world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 7, BLUE);
    assertRangeUntracked(text, 7, 13);
  }

  @Test
  void typingOverUnderlinedSelectionMarksSelectionDeletedAndTypedCharsChangedWithoutStrikethrough() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("<u>Hello</u> world");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, 5);
    specman.type(text, "Hi");

    assertEquals("HelloHi world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 7, BLUE);
  }

  @Test
  void disablingChangeModeAfterTypingOverSelectionStopsMarkingSubsequentChars() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, 5);
    specman.type(text, "Hi");
    specman.toggleChangeMode();
    specman.type(text, "!");

    assertEquals("HelloHi!", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 7, BLUE);
    assertRangeUntracked(text, 7, 8);
  }

  @Test
  void typingOverMultiParagraphSelectionMarksAllTypedCharsChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("<p>abc</p><p>def</p>");
    enableChangeMode(BLUE);

    selectModelRange(text, 1, 6);
    specman.type(text, "XY");

    assertEquals("abc\ndeXYf", text.getPlainText());
    assertRangeUntracked(text, 0, 1);
    assertRangeDeleted(text, 1, 3, BLUE);
    assertRangeDeleted(text, 4, 6, BLUE);
    assertRangeChanged(text, 6, 8, BLUE);
    assertRangeUntracked(text, 8, 9);
  }

  @Test
  void typingOverSelectionInIntroAndOutroMarksSelectionDeletedAndAllTypedCharsChanged() {
    TextEditArea introText = specman.getIntro().getFirstEditArea().asTextArea();
    TextEditArea outroText = specman.getOutro().getFirstEditArea().asTextArea();
    introText.setText("Intro text");
    outroText.setText("Outro text");
    enableChangeMode(BLUE);

    selectModelRange(introText, 0, "Intro".length());
    specman.type(introText, "New");
    assertEquals("IntroNew text", introText.getPlainText());
    assertRangeDeleted(introText, 0, 5, BLUE);
    assertRangeChanged(introText, 5, 8, BLUE);

    selectModelRange(outroText, 0, "Outro".length());
    specman.type(outroText, "End");
    assertEquals("OutroEnd text", outroText.getPlainText());
    assertRangeDeleted(outroText, 0, 5, BLUE);
    assertRangeChanged(outroText, 5, 8, BLUE);
  }

  @Test
  void undoAndRedoAfterTypingSingleCharOverUntrackedSelectionIsAtomic() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, "Hello".length());
    specman.type(text, "X");
    assertEquals("HelloX world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 6, BLUE);

    specman.undo();
    assertEquals("Hello world", text.getPlainText());
    assertRangeUntracked(text, 0, 11);

    specman.redo();
    assertEquals("HelloX world", text.getPlainText());
    assertRangeDeleted(text, 0, 5, BLUE);
    assertRangeChanged(text, 5, 6, BLUE);
  }

  @Test
  void controlShortcutDoesNotMarkSelectionAsDeleted() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, 5);
    int shortcutMask = UiInputConventions.menuShortcutMask();
    char keyChar = (shortcutMask == InputEvent.META_DOWN_MASK) ? 'c' : '\u0003';
    KeyEvent typed = new KeyEvent(text, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
      shortcutMask, KeyEvent.VK_UNDEFINED, keyChar);
    for (var listener : text.getKeyListeners()) {
      listener.keyTyped(typed);
    }

    assertEquals("Hello", text.getPlainText());
    assertNoChangeMarkups(text);
    assertRangeUntracked(text, 0, 5);
  }

  @Test
  void directReplaceSelectionOverUntrackedTextInChangeModeMarksAllInsertedCharsChanged() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("abc");
    enableChangeMode(BLUE);

    selectModelRange(text, 0, 3);
    text.replaceSelection("xy");

    assertEquals("xy", text.getPlainText());
    assertRangeChanged(text, 0, 2, BLUE);
  }

  @Test
  void typingOverSelectionWithChangeModeOffReplacesNormallyWithoutMarkups() {
    EinfacherSchrittView step = specman.clickNewSimpleStep();
    TextEditArea text = step.getFirstEditArea().asTextArea();
    text.setText("Hello world");

    selectModelRange(text, 0, 5);
    specman.type(text, "Hi");

    assertEquals("Hi world", text.getPlainText());
    assertNoChangeMarkups(text);
    assertRangeUntracked(text, 0, 8);
  }

  @Test
  void typingPlatformSpecialCharacterOverSelectionInChangeMode() {
    String originalOs = System.getProperty("os.name");
    try {
      // macOS: Option+L produces '@' (ALT_DOWN_MASK only)
      System.setProperty("os.name", "Mac OS X");
      UiInputConventions.reinitialize();
      EinfacherSchrittView macStep = specman.clickNewSimpleStep();
      TextEditArea macText = macStep.getFirstEditArea().asTextArea();
      macText.setText("abc");
      enableChangeMode(BLUE);
      selectModelRange(macText, 0, 3);
      specman.typeChar(macText, '@', InputEvent.ALT_DOWN_MASK);
      specman.type(macText, "x");
      assertEquals("abc@x", macText.getPlainText());
      assertRangeDeleted(macText, 0, 3, BLUE);
      assertRangeChanged(macText, 3, 5, BLUE);

      // Windows: AltGr (CTRL_DOWN_MASK | ALT_DOWN_MASK) produces '@'
      System.setProperty("os.name", "Windows 11");
      UiInputConventions.reinitialize();
      EinfacherSchrittView winStep = specman.clickNewSimpleStep();
      TextEditArea winText = winStep.getFirstEditArea().asTextArea();
      winText.setText("abc");
      selectModelRange(winText, 0, 3);
      specman.typeChar(winText, '@', InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK);
      specman.type(winText, "x");
      assertEquals("abc@x", winText.getPlainText());
      assertRangeDeleted(winText, 0, 3, BLUE);
      assertRangeChanged(winText, 3, 5, BLUE);
    }
    finally {
      if (originalOs == null) {
        System.clearProperty("os.name");
      }
      else {
        System.setProperty("os.name", originalOs);
      }
      UiInputConventions.reinitialize();
    }
  }

  private static void selectModelRange(TextEditArea text, int fromInclusive, int toExclusive) {
    text.select(VISIBLE_TEXT_START + fromInclusive, VISIBLE_TEXT_START + toExclusive);
  }

  private static void assertRangeChanged(TextEditArea text, int fromInclusive, int toExclusive, ChangeSet changeSet) {
    WrappedDocument doc = text.getWrappedDocument();
    for (int i = fromInclusive; i < toExclusive; i++) {
      WrappedElement el = doc.getCharacterElement(doc.fromModel(i));
      Object bg = el.getAttributes().getAttribute(CSS.Attribute.BACKGROUND_COLOR);
      assertEquals(changeSet.textHtmlColor(), bg != null ? bg.toString() : null,
        "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must have changeset background");
      assertFalse(elementHatDurchgestrichenenText(el),
        "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must NOT be struck through");
    }
  }

  private static void assertRangeDeleted(TextEditArea text, int fromInclusive, int toExclusive, ChangeSet changeSet) {
    WrappedDocument doc = text.getWrappedDocument();
    for (int i = fromInclusive; i < toExclusive; i++) {
      WrappedElement el = doc.getCharacterElement(doc.fromModel(i));
      Object bg = el.getAttributes().getAttribute(CSS.Attribute.BACKGROUND_COLOR);
      assertEquals(changeSet.textHtmlColor(), bg != null ? bg.toString() : null,
        "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must have changeset background");
      assertTrue(elementHatDurchgestrichenenText(el),
        "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must be struck through");
    }
  }

  private static void assertRangeUntracked(TextEditArea text, int fromInclusive, int toExclusive) {
    WrappedDocument doc = text.getWrappedDocument();
    for (int i = fromInclusive; i < toExclusive; i++) {
      WrappedElement el = doc.getCharacterElement(doc.fromModel(i));
      Object bg = el.getAttributes().getAttribute(CSS.Attribute.BACKGROUND_COLOR);
      assertNull(bg, "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must have no background");
      assertFalse(elementHatDurchgestrichenenText(el),
        "char at model index " + i + " ('" + text.getPlainText().charAt(i) + "') must NOT be struck through");
    }
  }

  private static void assertPaintsColor(TextEditArea text, Color expectedColor) {
    specman.layoutComponents();
    text.setSize(500, 80);
    BufferedImage img = new BufferedImage(500, 80, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = img.createGraphics();
    text.paint(g);
    g.dispose();
    int expectedRgb = expectedColor.getRGB() & 0xFFFFFF;
    int paintedPixels = 0;
    for (int y = 0; y < img.getHeight(); y++) {
      for (int x = 0; x < img.getWidth(); x++) {
        if ((img.getRGB(x, y) & 0xFFFFFF) == expectedRgb) {
          paintedPixels++;
        }
      }
    }
    assertTrue(paintedPixels > 0,
      "Expected rendered image to contain pixels of " + expectedColor + " but found 0. HTML:\n" + text.getText());
  }
}
