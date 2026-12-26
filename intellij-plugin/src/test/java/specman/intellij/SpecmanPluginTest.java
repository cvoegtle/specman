package specman.intellij;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorPolicy;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.util.ui.UIUtil;
import specman.EditorContext;
import specman.EditorScope;
import specman.Specman;
import specman.model.ModelEnvelope;
import specman.model.v001.StruktogrammModel_V001;
import specman.model.v002.DiagramModel_V002;
import specman.model.v002.io.ModelFileReader_V002;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Verifies IntelliJ plugin registration: {@link NsdFileType}, {@link SpecmanFileEditorProvider},
 * and the Specman IDE actions.
 */
public class SpecmanPluginTest extends BasePlatformTestCase {

  public void testNsdFileTypeIsRegistered() {
    FileType fileType = FileTypeManager.getInstance().getFileTypeByExtension("nsd");
    assertSame(NsdFileType.INSTANCE, fileType);
    assertEquals("nsd", fileType.getDefaultExtension());
  }

  public void testFileEditorProviderAcceptsLocalNsdFiles() throws Exception {
    File tempNsd = Files.createTempFile("specman-plugin-test", ".nsd").toFile();
    File tempTxt = Files.createTempFile("specman-plugin-test", ".txt").toFile();
    try {
      VirtualFile nsdVFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempNsd);
      VirtualFile txtVFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempTxt);
      assertNotNull(nsdVFile);
      assertNotNull(txtVFile);

      SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
      assertTrue(provider.accept(getProject(), nsdVFile));
      assertFalse(provider.accept(getProject(), txtVFile));
      assertEquals(FileEditorPolicy.PLACE_BEFORE_DEFAULT_EDITOR, provider.getPolicy());
    }
    finally {
      tempNsd.delete();
      tempTxt.delete();
    }
  }

  public void testSpecmanActionsAreRegistered() {
    ActionManager actionManager = ActionManager.getInstance();
    assertNotNull(actionManager.getAction("Specman.NewNsdFile"));
    assertNotNull(actionManager.getAction("Specman.SanitizeNsdFile"));
  }

  public void testVisualFileEditorOpensRealV2DiagramAndDisposesCleanly() throws Exception {
    File sampleNsd = new File("../doc/goodmorning.nsd").getCanonicalFile();
    assertTrue("Sample .nsd file must exist: " + sampleNsd, sampleNsd.isFile());

    VirtualFile vFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(sampleNsd);
    assertNotNull(vFile);

    SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
    FileEditor editor = provider.createEditor(getProject(), vFile);
    try {
      assertTrue(editor instanceof SpecmanFileEditor);
      assertNotNull(editor.getComponent());
      assertEquals("Specman", editor.getName());
      assertTrue(editor.isValid());
      // Let the scheduled invokeLater initial load execute on EDT
      UIUtil.dispatchAllInvocationEvents();
      assertFalse(editor.isModified());
    }
    finally {
      Disposer.dispose(editor);
    }
  }

  public void testLegacyV1AndV2ModelsReadWithPlatformJackson() throws Exception {
    File v1File = new File("../specman-reference-v1.2-model-v1.nsd").getCanonicalFile();
    assertTrue("V1 reference file must exist: " + v1File, v1File.isFile());

    Specman tempEditor = new Specman(null, null, new IntelliJSpecmanHost(getProject(), m -> {
    }, f -> {
    }));
    try (EditorScope scope = EditorContext.use(tempEditor)) {
      ObjectMapper mapper = new ObjectMapper();
      mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
      mapper.enableDefaultTyping();
      ModelEnvelope v1Envelope = mapper.readValue(v1File, ModelEnvelope.class);
      assertNotNull(v1Envelope);
      assertTrue(v1Envelope.model instanceof StruktogrammModel_V001);
    }
    finally {
      tempEditor.dispose();
    }

    File v2File = new File("../doc/goodmorning.nsd").getCanonicalFile();
    DiagramModel_V002 v2Model = ModelFileReader_V002.read(v2File);
    assertNotNull(v2Model);
    assertFalse(v2Model.queryAllSteps().isEmpty());
  }

  public void testDeselectNotifyAutoSavesPreservesUndoAndIgnoresVfsEcho() throws Exception {
    File tempNsd = Files.createTempFile("specman-autosave-deselect", ".nsd").toFile();
    try {
      String original = Files.readString(new File("../doc/goodmorning.nsd").toPath(), StandardCharsets.UTF_8);
      Files.writeString(tempNsd.toPath(), original, StandardCharsets.UTF_8);

      VirtualFile vFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempNsd);
      assertNotNull(vFile);

      SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
      SpecmanFileEditor editor = (SpecmanFileEditor) provider.createEditor(getProject(), vFile);
      try {
        UIUtil.dispatchAllInvocationEvents();
        assertFalse(editor.isModified());

        Specman specman = editor.getSpecmanEditorForTest();
        assertNotNull(specman);
        try (EditorScope scope = EditorContext.use(specman)) {
          specman.setDiagrammbreite(specman.getDiagrammbreite() + 123);
          specman.getUndoManager().addEdit(new javax.swing.undo.AbstractUndoableEdit());
        }
        assertTrue(editor.isModified());
        assertTrue(specman.getUndoManager().canUndo());

        editor.deselectNotify();
        UIUtil.dispatchAllInvocationEvents();

        assertFalse(editor.isModified());
        assertTrue("Auto-save on tab switch must preserve undo stack", specman.getUndoManager().canUndo());
        String saved = Files.readString(tempNsd.toPath(), StandardCharsets.UTF_8);
        assertFalse("Expected updated diagram written to disk", saved.equals(original));

        // Simulated delayed VFS echo of the exact bytes we just saved must not reload or wipe undo.
        editor.handleExternalFileChange();
        assertTrue("Self-save VFS echo must not trigger reload", specman.getUndoManager().canUndo());
      }
      finally {
        Disposer.dispose(editor);
      }
    }
    finally {
      tempNsd.delete();
    }
  }

  public void testDisposeAutoSavesUnsavedChanges() throws Exception {
    File tempNsd = Files.createTempFile("specman-autosave-dispose", ".nsd").toFile();
    try {
      String original = Files.readString(new File("../doc/goodmorning.nsd").toPath(), StandardCharsets.UTF_8);
      Files.writeString(tempNsd.toPath(), original, StandardCharsets.UTF_8);

      VirtualFile vFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempNsd);
      assertNotNull(vFile);

      SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
      SpecmanFileEditor editor = (SpecmanFileEditor) provider.createEditor(getProject(), vFile);
      UIUtil.dispatchAllInvocationEvents();
      Specman specman = editor.getSpecmanEditorForTest();
      try (EditorScope scope = EditorContext.use(specman)) {
        specman.setDiagrammbreite(specman.getDiagrammbreite() + 77);
        specman.getUndoManager().addEdit(new javax.swing.undo.AbstractUndoableEdit());
      }
      assertTrue(editor.isModified());

      Disposer.dispose(editor);

      String saved = Files.readString(tempNsd.toPath(), StandardCharsets.UTF_8);
      assertFalse("Expected unsaved changes to be saved on dispose", saved.equals(original));
    }
    finally {
      tempNsd.delete();
    }
  }

  public void testParseErrorFileIsNotOverwrittenOnDeselectOrDispose() throws Exception {
    File tempNsd = Files.createTempFile("specman-parse-error", ".nsd").toFile();
    String broken = "not valid specman content";
    try {
      Files.writeString(tempNsd.toPath(), broken, StandardCharsets.UTF_8);
      VirtualFile vFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempNsd);
      assertNotNull(vFile);

      SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
      SpecmanFileEditor editor = (SpecmanFileEditor) provider.createEditor(getProject(), vFile);
      UIUtil.dispatchAllInvocationEvents();
      editor.deselectNotify();
      Disposer.dispose(editor);

      assertEquals(broken, Files.readString(tempNsd.toPath(), StandardCharsets.UTF_8));
    }
    finally {
      tempNsd.delete();
    }
  }

  public void testSelectNotifyReloadsExternalDiskChanges() throws Exception {
    File tempNsd = Files.createTempFile("specman-select-reload", ".nsd").toFile();
    try {
      String original = Files.readString(new File("../doc/goodmorning.nsd").toPath(), StandardCharsets.UTF_8);
      Files.writeString(tempNsd.toPath(), original, StandardCharsets.UTF_8);

      VirtualFile vFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempNsd);
      assertNotNull(vFile);

      SpecmanFileEditorProvider provider = new SpecmanFileEditorProvider();
      SpecmanFileEditor editor = (SpecmanFileEditor) provider.createEditor(getProject(), vFile);
      try {
        UIUtil.dispatchAllInvocationEvents();
        Specman specman = editor.getSpecmanEditorForTest();
        assertNotNull(specman);
        int oldWidth = specman.getDiagrammbreite();
        assertTrue(oldWidth != 912);

        String externallyModified = original.replaceFirst("width=\\d+", "width=912");
        assertFalse("Expected width= replacement in sample diagram", externallyModified.equals(original));
        Files.writeString(tempNsd.toPath(), externallyModified, StandardCharsets.UTF_8);

        editor.selectNotify();
        UIUtil.dispatchAllInvocationEvents();

        assertEquals(912, specman.getDiagrammbreite());
        assertFalse(editor.isModified());
      }
      finally {
        Disposer.dispose(editor);
      }
    }
    finally {
      tempNsd.delete();
    }
  }

}
