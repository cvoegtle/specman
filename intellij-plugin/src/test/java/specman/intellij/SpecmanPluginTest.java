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

}
