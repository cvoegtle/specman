package specman.intellij;

import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorPolicy;
import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

/**
 * Opens local {@code .nsd} files with the visual {@link SpecmanFileEditor} as the primary tab,
 * keeping IntelliJ's built-in Text tab right beside it.
 */
public final class SpecmanFileEditorProvider implements FileEditorProvider, DumbAware {

  public static final String EDITOR_TYPE_ID = "specman-visual-editor";

  @Override
  public boolean accept(@NotNull Project project, @NotNull VirtualFile file) {
    return file.isInLocalFileSystem()
        && NsdFileType.EXTENSION.equalsIgnoreCase(file.getExtension());
  }

  @Override
  public @NotNull FileEditor createEditor(@NotNull Project project, @NotNull VirtualFile file) {
    return new SpecmanFileEditor(project, file);
  }

  @Override
  public @NotNull String getEditorTypeId() {
    return EDITOR_TYPE_ID;
  }

  @Override
  public @NotNull FileEditorPolicy getPolicy() {
    return FileEditorPolicy.PLACE_BEFORE_DEFAULT_EDITOR;
  }

}
