package common;

import com.formdev.flatlaf.FlatLaf;

import javax.swing.UIManager;
import java.awt.Color;

/**
 * Resolves UI colors and detects dark non-FlatLaf Look &amp; Feels (such as IntelliJ IDEA's
 * Darcula / Dark theme) so Swing components adapt cleanly without affecting standalone FlatLightLaf.
 */
public final class ThemeColors {

  private static final Color DEFAULT_DARK_PANEL_BG = new Color(0x2B, 0x2D, 0x30);
  private static final Color DEFAULT_DARK_TEXT_FG = new Color(0xDF, 0xE1, 0xE5);
  private static final Color DEFAULT_DARK_SELECTION_BG = new Color(0x2E, 0x43, 0x6E);

  private ThemeColors() {
  }

  public static boolean isFlatLaf() {
    return UIManager.getLookAndFeel() instanceof FlatLaf;
  }

  public static boolean isDark(Color color) {
    if (color == null) {
      return false;
    }
    double luminance = (0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue()) / 255.0;
    return luminance < 0.5;
  }

  public static boolean isDarkTheme() {
    return isDark(UIManager.getColor("Panel.background"));
  }

  public static boolean isNonFlatDarkTheme() {
    return !isFlatLaf() && isDarkTheme();
  }

  public static Color panelBackground() {
    Color color = UIManager.getColor("Panel.background");
    if (color != null) {
      return color;
    }
    return isDarkTheme() ? DEFAULT_DARK_PANEL_BG : Color.WHITE;
  }

  public static Color labelForeground() {
    Color color = UIManager.getColor("Label.foreground");
    if (isDarkTheme()) {
      return (color != null && !isDark(color)) ? color : DEFAULT_DARK_TEXT_FG;
    }
    return color != null ? color : Color.BLACK;
  }

  public static Color borderColor() {
    Color color = UIManager.getColor("Component.borderColor");
    if (color != null) {
      return color;
    }
    Color separator = UIManager.getColor("Separator.foreground");
    return separator != null ? separator : Color.LIGHT_GRAY;
  }

  public static Color darkSurfaceBackground(String... keys) {
    for (String key : keys) {
      Color color = UIManager.getColor(key);
      if (color != null && isDark(color)) {
        return color;
      }
    }
    Color panel = panelBackground();
    return isDark(panel) ? panel : DEFAULT_DARK_PANEL_BG;
  }

  public static Color lightTextForeground(String... keys) {
    for (String key : keys) {
      Color color = UIManager.getColor(key);
      if (color != null && !isDark(color)) {
        return color;
      }
    }
    return DEFAULT_DARK_TEXT_FG;
  }

  public static Color selectionBackground() {
    Color list = UIManager.getColor("List.selectionBackground");
    if (list != null) {
      return list;
    }
    Color table = UIManager.getColor("Table.selectionBackground");
    return table != null ? table : DEFAULT_DARK_SELECTION_BG;
  }

  public static Color selectionForeground() {
    Color list = UIManager.getColor("List.selectionForeground");
    if (list != null) {
      return list;
    }
    Color table = UIManager.getColor("Table.selectionForeground");
    return table != null ? table : Color.WHITE;
  }
}
