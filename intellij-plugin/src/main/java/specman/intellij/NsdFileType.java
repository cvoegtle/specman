package specman.intellij;

import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.fileTypes.PlainTextLanguage;
import com.intellij.openapi.util.IconLoader;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;

/**
 * Registers {@code .nsd} files as text-compatible Specman specification diagrams so IntelliJ's
 * visual {@link SpecmanFileEditor}, built-in Text tab, Git diff, and search all work seamlessly.
 */
public final class NsdFileType extends LanguageFileType {

  public static final NsdFileType INSTANCE = new NsdFileType();
  public static final String EXTENSION = "nsd";

  private static final Icon ICON = IconLoader.getIcon("/icons/nsd-file.svg", NsdFileType.class);

  private NsdFileType() {
    super(PlainTextLanguage.INSTANCE);
  }

  @Override
  public @NotNull String getName() {
    return "Specman Diagram";
  }

  @Override
  public @NotNull String getDescription() {
    return "Specman specification diagram (.nsd)";
  }

  @Override
  public @NotNull String getDefaultExtension() {
    return EXTENSION;
  }

  @Override
  public Icon getIcon() {
    return ICON;
  }

}
