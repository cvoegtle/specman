package specman.intellij;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import specman.ChangeInfo;
import specman.ChangeSet;
import specman.WorkingAreaPanel;
import specman.model.v002.AbstractStepModel_V002;
import specman.model.v002.DiagramModel_V002;
import specman.model.v002.EditorContentModel_V002;
import specman.model.v002.StepSequenceModel_V002;
import specman.model.v002.io.ModelSerializer_V002;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Project View action ("New -> Specman Specification (.nsd)") that creates a valid empty
 * V2 {@code .nsd} file and opens it directly in {@link SpecmanFileEditor}.
 */
public final class NewNsdFileAction extends AnAction implements DumbAware {

  public NewNsdFileAction() {
    super("Specman Specification (.nsd)", "Create a new Specman specification diagram", NsdFileType.INSTANCE.getIcon());
  }

  @Override
  public @NotNull ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.BGT;
  }

  @Override
  public void update(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    VirtualFile targetDir = resolveDirectory(e);
    e.getPresentation().setEnabledAndVisible(project != null && targetDir != null && targetDir.isInLocalFileSystem());
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    VirtualFile directory = resolveDirectory(e);
    if (project == null || directory == null) {
      return;
    }

    String input = Messages.showInputDialog(
        project,
        "Enter name for the new Specman specification:",
        "New Specman Specification",
        NsdFileType.INSTANCE.getIcon());
    if (input == null || input.isBlank()) {
      return;
    }

    String fileName = input.trim();
    if (!fileName.toLowerCase().endsWith("." + NsdFileType.EXTENSION)) {
      fileName = fileName + "." + NsdFileType.EXTENSION;
    }

    if (directory.findChild(fileName) != null) {
      Messages.showErrorDialog(project, "File '" + fileName + "' already exists.", "Cannot Create Specman File");
      return;
    }

    final String finalFileName = fileName;
    try {
      VirtualFile created = WriteAction.compute(() -> {
        VirtualFile file = directory.createChildData(this, finalFileName);
        file.setBinaryContent(createEmptyDiagramBytes());
        return file;
      });
      FileEditorManager.getInstance(project).openFile(created);
    }
    catch (IOException ex) {
      Messages.showErrorDialog(project, "Failed to create file: " + ex.getMessage(), "Cannot Create Specman File");
    }
  }

  private static byte[] createEmptyDiagramBytes() {
    StepSequenceModel_V002 mainSequence = new StepSequenceModel_V002(
        AbstractStepModel_V002.generateId(),
        ChangeInfo.untracked(),
        null);
    DiagramModel_V002 model = new DiagramModel_V002(
        "frame0",
        WorkingAreaPanel.INITIAL_DIAGRAMM_WIDTH,
        100,
        false,
        mainSequence,
        EditorContentModel_V002.empty(),
        EditorContentModel_V002.empty(),
        null,
        ChangeSet.DEFAULT.name);
    String serialized = new ModelSerializer_V002().serialize(model);
    return serialized.getBytes(StandardCharsets.UTF_8);
  }

  private static VirtualFile resolveDirectory(AnActionEvent e) {
    VirtualFile file = e.getData(CommonDataKeys.VIRTUAL_FILE);
    if (file == null) {
      return null;
    }
    return file.isDirectory() ? file : file.getParent();
  }

}
