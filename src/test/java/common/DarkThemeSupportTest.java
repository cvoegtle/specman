package common;

import net.atlanticbb.tantlinger.shef.HTMLEditorPane;
import org.junit.jupiter.api.Test;
import specman.editarea.image.SourceFileChooser;
import specman.editarea.image.classman.ClassmanImageEditArea;
import specman.i18n.IHeaderPanel;
import specman.menubar.SpecmanMenuBar;
import specman.ops.SpecmanOpContext;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicTableHeaderUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.undo.UndoManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DarkThemeSupportTest {

  private static final Color DARK_PANEL_BG = new Color(0x2B, 0x2D, 0x30);
  private static final Color DARK_LIST_BG = new Color(0x1E, 0x1F, 0x22);
  private static final Color DARK_FIELD_BG = new Color(0x26, 0x28, 0x2E);
  private static final Color LIGHT_TEXT_FG = new Color(0xDF, 0xE1, 0xE5);
  private static final Color DARK_SEL_BG = new Color(0x2E, 0x43, 0x6E);
  private static final Color DARK_BORDER = new Color(0x4E, 0x51, 0x57);

  @Test
  void isDarkDistinguishesDarkAndLightColors() {
    assertTrue(ThemeColors.isDark(DARK_PANEL_BG));
    assertTrue(ThemeColors.isDark(Color.BLACK));
    assertFalse(ThemeColors.isDark(Color.WHITE));
    assertFalse(ThemeColors.isDark(LIGHT_TEXT_FG));
    assertFalse(ThemeColors.isDark(null));
  }

  @Test
  void menuBarUsesDarkBackgroundAndLightForegroundInNonFlatDarkTheme() throws Exception {
    withDarkNonFlatTheme(() -> {
      JMenuBar bar = createRealSpecmanMenuBar();
      bar.setSize(400, 24);

      assertTrue(bar.isOpaque());
      assertEquals(DARK_PANEL_BG, bar.getBackground());
      assertTrue(bar.getMenuCount() > 0);
      for (int i = 0; i < bar.getMenuCount(); i++) {
        JMenu menu = bar.getMenu(i);
        assertNotNull(menu);
        assertEquals(LIGHT_TEXT_FG, menu.getForeground());
        assertFalse(menu.isOpaque());
      }

      BufferedImage image = new BufferedImage(400, 24, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = image.createGraphics();
      try {
        bar.paint(g2);
      }
      finally {
        g2.dispose();
      }
      Color paintedPixel = new Color(image.getRGB(390, 12));
      assertEquals(DARK_PANEL_BG, paintedPixel);
    });
  }

  @Test
  void themedFileChooserStylesListsTablesTextFieldsAndPanelsInDarkMode() throws Exception {
    withDarkNonFlatTheme(() -> {
      JFileChooser chooser = new JFileChooser();
      JPanel customPanel = new JPanel();
      JList<String> list = new JList<>(new String[] {"alpha.nsd", "beta.nsd"});
      JTable table = new JTable(new DefaultTableModel(
          new Object[][] {{"alpha.nsd", new Date()}},
          new Object[] {"Name", "Modified"}) {
        @Override
        public Class<?> getColumnClass(int columnIndex) {
          return columnIndex == 1 ? Date.class : String.class;
        }
      });
      table.setDefaultRenderer(Date.class, new DefaultTableCellRenderer() {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
          Component c = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
          c.setEnabled(false);
          return c;
        }
      });
      JTextField field = new JTextField("alpha.nsd");
      customPanel.add(list);
      customPanel.add(table);
      customPanel.add(table.getTableHeader());
      customPanel.add(field);
      chooser.add(customPanel);

      ThemedFileChoosers.applyTheme(chooser, null);

      assertEquals(DARK_PANEL_BG, chooser.getBackground());
      assertEquals(DARK_PANEL_BG, customPanel.getBackground());

      assertEquals(DARK_LIST_BG, list.getBackground());
      assertEquals(LIGHT_TEXT_FG, list.getForeground());
      Component listCell = list.getCellRenderer().getListCellRendererComponent(list, "alpha.nsd", 0, false, false);
      assertEquals(DARK_LIST_BG, listCell.getBackground());
      assertEquals(LIGHT_TEXT_FG, listCell.getForeground());
      Component selectedListCell = list.getCellRenderer().getListCellRendererComponent(list, "alpha.nsd", 0, true, false);
      assertEquals(DARK_SEL_BG, selectedListCell.getBackground());
      assertEquals(Color.WHITE, selectedListCell.getForeground());

      assertEquals(DARK_LIST_BG, table.getBackground());
      assertEquals(LIGHT_TEXT_FG, table.getForeground());
      Component tableCell = table.getDefaultRenderer(Object.class)
          .getTableCellRendererComponent(table, "alpha.nsd", false, false, 0, 0);
      assertEquals(DARK_LIST_BG, tableCell.getBackground());
      assertEquals(LIGHT_TEXT_FG, tableCell.getForeground());

      // Disabled Date cell (as produced by AquaFileChooserUI for non-matching files) must remain readable
      Component disabledDateCell = table.getDefaultRenderer(Date.class)
          .getTableCellRendererComponent(table, new Date(), false, false, 0, 1);
      assertTrue(disabledDateCell.isEnabled());
      assertEquals(DARK_LIST_BG, disabledDateCell.getBackground());
      assertFalse(ThemeColors.isDark(disabledDateCell.getForeground()),
          "Expected readable disabled foreground, got " + disabledDateCell.getForeground());

      // Table header must use BasicTableHeaderUI with dark background and light text
      JTableHeader header = table.getTableHeader();
      assertTrue(header.getUI() instanceof BasicTableHeaderUI);
      Component headerCell = header.getDefaultRenderer()
          .getTableCellRendererComponent(table, "Name", false, false, -1, 0);
      assertTrue(headerCell.isOpaque());
      assertEquals(DARK_PANEL_BG, headerCell.getBackground());
      assertEquals(LIGHT_TEXT_FG, headerCell.getForeground());

      assertEquals(DARK_FIELD_BG, field.getBackground());
      assertEquals(LIGHT_TEXT_FG, field.getForeground());

      // Dynamic child added later (e.g. switching file chooser view) is styled automatically
      JTextField lateField = new JTextField("late");
      customPanel.add(lateField);
      assertEquals(DARK_FIELD_BG, lateField.getBackground());
      assertEquals(LIGHT_TEXT_FG, lateField.getForeground());

      // Verify existing nested file chooser lists/fields/panels are readable
      List<JTextField> allFields = findAll(chooser, JTextField.class);
      assertFalse(allFields.isEmpty());
      for (JTextField f : allFields) {
        assertTrue(ThemeColors.isDark(f.getBackground()), "Expected dark background on " + f);
        assertFalse(ThemeColors.isDark(f.getForeground()), "Expected light foreground on " + f);
      }
    });
  }

  @Test
  void sourceFileChooserPlacesStoragePanelInVerticalBoxAncestor() throws Exception {
    withDarkNonFlatTheme(() -> {
      SourceFileChooser chooser = new SourceFileChooser(ClassmanImageEditArea.FILE_KIND, null, true);
      JPanel contentPane = new JPanel(new BorderLayout());
      JPanel bottomVertical = new JPanel();
      bottomVertical.setLayout(new BoxLayout(bottomVertical, BoxLayout.Y_AXIS));
      JPanel horizontalOuter = new JPanel(new BorderLayout());
      JPanel horizontalButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      JButton cancel = new JButton("Abbrechen");
      horizontalButtons.add(cancel);
      horizontalOuter.add(horizontalButtons, BorderLayout.EAST);
      bottomVertical.add(horizontalOuter);
      contentPane.add(bottomVertical, BorderLayout.SOUTH);

      java.lang.reflect.Method addStoragePanel =
          SourceFileChooser.class.getDeclaredMethod("addStoragePanel", Container.class, JButton.class);
      addStoragePanel.setAccessible(true);
      addStoragePanel.invoke(chooser, contentPane, cancel);

      java.lang.reflect.Method storagePanelMethod = SourceFileChooser.class.getDeclaredMethod("storagePanel");
      storagePanelMethod.setAccessible(true);
      JPanel storagePanel = (JPanel) storagePanelMethod.invoke(chooser);
      assertEquals(bottomVertical, storagePanel.getParent());
      assertEquals(0, bottomVertical.getComponentZOrder(storagePanel));
    });
  }

  @Test
  void headerPanelPaintsDarkGradientWithoutError() throws Exception {
    withDarkNonFlatTheme(() -> {
      IHeaderPanel header = new IHeaderPanel("dialog.catch.link.title", "dialog.catch.link.description", null);
      header.setSize(400, 80);
      header.doLayout();

      BufferedImage image = new BufferedImage(400, 80, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = image.createGraphics();
      try {
        header.paint(g2);
      }
      finally {
        g2.dispose();
      }
      Color leftBg = new Color(image.getRGB(5, 75));
      Color rightBg = new Color(image.getRGB(395, 75));
      assertTrue(ThemeColors.isDark(leftBg), "Expected dark header left background, got " + leftBg);
      assertTrue(ThemeColors.isDark(rightBg), "Expected dark header right background, got " + rightBg);
      assertNotNull(header.getBorder());
    });
  }

  private static JMenuBar createRealSpecmanMenuBar() {
    SpecmanOpContext context = (SpecmanOpContext) Proxy.newProxyInstance(
        SpecmanOpContext.class.getClassLoader(),
        new Class<?>[] {SpecmanOpContext.class},
        (proxy, method, args) -> {
          if ("isEmbedded".equals(method.getName())) {
            return true;
          }
          Class<?> returnType = method.getReturnType();
          if (returnType == boolean.class) {
            return false;
          }
          if (returnType == int.class) {
            return 0;
          }
          return null;
        });
    HTMLEditorPane shef = new HTMLEditorPane(new UndoManager());
    return new SpecmanMenuBar(context, shef);
  }

  private static <T extends Component> List<T> findAll(Component root, Class<T> type) {
    List<T> result = new ArrayList<>();
    if (type.isInstance(root)) {
      result.add(type.cast(root));
    }
    if (root instanceof Container container) {
      for (Component child : container.getComponents()) {
        result.addAll(findAll(child, type));
      }
    }
    return result;
  }

  private static void withDarkNonFlatTheme(ThrowingRunnable action) throws Exception {
    LookAndFeel previousLaf = UIManager.getLookAndFeel();
    Map<String, Color> overrides = new LinkedHashMap<>();
    overrides.put("Panel.background", DARK_PANEL_BG);
    overrides.put("Label.foreground", LIGHT_TEXT_FG);
    overrides.put("List.background", DARK_LIST_BG);
    overrides.put("List.foreground", LIGHT_TEXT_FG);
    overrides.put("List.selectionBackground", DARK_SEL_BG);
    overrides.put("List.selectionForeground", Color.WHITE);
    overrides.put("Table.background", DARK_LIST_BG);
    overrides.put("Table.foreground", LIGHT_TEXT_FG);
    overrides.put("TextField.background", DARK_FIELD_BG);
    overrides.put("TextField.foreground", LIGHT_TEXT_FG);
    overrides.put("Component.borderColor", DARK_BORDER);

    Map<String, Object> previousColors = new LinkedHashMap<>();
    for (String key : overrides.keySet()) {
      previousColors.put(key, UIManager.get(key));
    }

    try {
      UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
      overrides.forEach(UIManager::put);
      assertTrue(ThemeColors.isNonFlatDarkTheme());
      action.run();
    }
    finally {
      previousColors.forEach(UIManager::put);
      if (previousLaf != null) {
        UIManager.setLookAndFeel(previousLaf);
      }
    }
  }

  @FunctionalInterface
  private interface ThrowingRunnable {
    void run() throws Exception;
  }
}
