package common;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.JViewport;
import javax.swing.ListCellRenderer;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.TableColumnModelEvent;
import javax.swing.event.TableColumnModelListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicTableHeaderUI;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.text.JTextComponent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.HeadlessException;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.Date;

/**
 * Applies readable dark colors to Swing {@link JFileChooser} dialogs when running under a dark
 * non-FlatLaf Look &amp; Feel (where JDK file chooser UIs can mix light backgrounds with light text).
 */
public final class ThemedFileChoosers {

  private static final String CONTAINER_LISTENER_KEY = "specman.themedFileChooser.containerListener";
  private static final String PROPERTY_LISTENER_KEY = "specman.themedFileChooser.propertyListener";
  private static final String TABLE_COLUMN_LISTENER_KEY = "specman.themedFileChooser.tableColumnListener";
  private static final String HEADER_UI_APPLIED_KEY = "specman.themedFileChooser.headerUiApplied";
  private static final Color DEFAULT_DARK_DISABLED_FG = new Color(0x8C, 0x8F, 0x96);
  private static final double MIN_READABLE_DISABLED_LUMINANCE = 0.40;

  private ThemedFileChoosers() {
  }

  public static void applyTheme(JFileChooser chooser, JDialog dialog) {
    if (!ThemeColors.isNonFlatDarkTheme()) {
      return;
    }
    Palette palette = Palette.fromCurrentTheme();
    if (dialog != null && dialog.getContentPane() != null) {
      dialog.getContentPane().setBackground(palette.panelBg);
      dialog.getContentPane().setForeground(palette.labelFg);
      styleTree(dialog.getContentPane(), palette);
    }
    if (chooser != null) {
      styleTree(chooser, palette);
      attachChooserPropertyListener(chooser, palette);
    }
  }

  public static File showOpenDialog(Component parent, String title, File initialDirectory, File suggestedFile,
                                    boolean acceptAllFilter, String filterDescription, String... extensions) {
    JFileChooser chooser = createChooser(title, initialDirectory, suggestedFile, acceptAllFilter, filterDescription, extensions);
    return chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile() : null;
  }

  public static File showSaveDialog(Component parent, String title, File initialDirectory, File suggestedFile,
                                    boolean acceptAllFilter, String filterDescription, String... extensions) {
    JFileChooser chooser = createChooser(title, initialDirectory, suggestedFile, acceptAllFilter, filterDescription, extensions);
    return chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile() : null;
  }

  private static JFileChooser createChooser(String title, File initialDirectory, File suggestedFile,
                                            boolean acceptAllFilter, String filterDescription, String... extensions) {
    JFileChooser chooser = new JFileChooser(initialDirectory) {
      @Override
      protected JDialog createDialog(Component parent) throws HeadlessException {
        JDialog dialog = super.createDialog(parent);
        applyTheme(this, dialog);
        return dialog;
      }
    };
    if (title != null && !title.isBlank()) {
      chooser.setDialogTitle(title);
    }
    chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
    chooser.setAcceptAllFileFilterUsed(acceptAllFilter);
    if (extensions != null && extensions.length > 0) {
      String description = (filterDescription != null && !filterDescription.isBlank())
          ? filterDescription
          : String.join(", ", extensions);
      FileNameExtensionFilter filter = new FileNameExtensionFilter(description, extensions);
      chooser.addChoosableFileFilter(filter);
      chooser.setFileFilter(filter);
    }
    if (suggestedFile != null) {
      chooser.setSelectedFile(suggestedFile);
    }
    return chooser;
  }

  private static void attachChooserPropertyListener(JFileChooser chooser, Palette palette) {
    if (Boolean.TRUE.equals(chooser.getClientProperty(PROPERTY_LISTENER_KEY))) {
      return;
    }
    chooser.putClientProperty(PROPERTY_LISTENER_KEY, Boolean.TRUE);
    PropertyChangeListener listener = evt -> {
      String name = evt.getPropertyName();
      if ("viewType".equals(name) || JFileChooser.DIRECTORY_CHANGED_PROPERTY.equals(name)) {
        SwingUtilities.invokeLater(() -> styleTree(chooser, palette));
      }
    };
    chooser.addPropertyChangeListener(listener);
  }

  private static void styleTree(Component component, Palette palette) {
    if (component == null) {
      return;
    }
    styleComponent(component, palette);
    if (component instanceof Container container) {
      attachContainerListener(container, palette);
      for (Component child : container.getComponents()) {
        styleTree(child, palette);
      }
    }
  }

  private static void attachContainerListener(Container container, Palette palette) {
    if (container instanceof JComponent jComponent) {
      if (Boolean.TRUE.equals(jComponent.getClientProperty(CONTAINER_LISTENER_KEY))) {
        return;
      }
      jComponent.putClientProperty(CONTAINER_LISTENER_KEY, Boolean.TRUE);
      container.addContainerListener(new ContainerAdapter() {
        @Override
        public void componentAdded(ContainerEvent e) {
          styleTree(e.getChild(), palette);
        }
      });
    }
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static void styleComponent(Component component, Palette palette) {
    if (component instanceof JFileChooser
        || component instanceof JPanel
        || component instanceof JToolBar
        || component instanceof Box) {
      component.setBackground(palette.panelBg);
      component.setForeground(palette.labelFg);
    }
    else if (component instanceof JScrollPane scrollPane) {
      scrollPane.setBackground(palette.listBg);
      if (scrollPane.getViewport() != null) {
        scrollPane.getViewport().setBackground(palette.listBg);
      }
      styleScrollPaneCorners(scrollPane, palette);
    }
    else if (component instanceof JViewport viewport) {
      viewport.setBackground(palette.listBg);
    }
    else if (component instanceof JList list) {
      list.setBackground(palette.listBg);
      list.setForeground(palette.listFg);
      list.setSelectionBackground(palette.selBg);
      list.setSelectionForeground(palette.selFg);
      ListCellRenderer renderer = list.getCellRenderer();
      if (!(renderer instanceof ThemedListCellRenderer)) {
        list.setCellRenderer(new ThemedListCellRenderer(
            renderer, palette.listBg, palette.listFg, palette.disabledFg, palette.selBg, palette.selFg));
      }
    }
    else if (component instanceof JTable table) {
      styleTable(table, palette);
    }
    else if (component instanceof JTableHeader header) {
      styleTableHeader(header, palette);
    }
    else if (component instanceof JTextComponent textComponent) {
      textComponent.setBackground(palette.fieldBg);
      textComponent.setForeground(palette.fieldFg);
      textComponent.setCaretColor(palette.fieldFg);
    }
    else if (component instanceof JComboBox comboBox) {
      comboBox.setBackground(palette.fieldBg);
      comboBox.setForeground(palette.fieldFg);
      ListCellRenderer renderer = comboBox.getRenderer();
      if (!(renderer instanceof ThemedListCellRenderer)) {
        comboBox.setRenderer(new ThemedListCellRenderer(
            renderer, palette.fieldBg, palette.fieldFg, palette.disabledFg, palette.selBg, palette.selFg));
      }
    }
    else if (component instanceof JLabel
        || component instanceof JCheckBox
        || component instanceof JRadioButton) {
      component.setForeground(palette.labelFg);
      if (component.isOpaque()) {
        component.setBackground(palette.panelBg);
      }
    }
    else if (component instanceof JButton || component instanceof JToggleButton) {
      component.setForeground(palette.labelFg);
    }
  }

  private static void styleScrollPaneCorners(JScrollPane scrollPane, Palette palette) {
    String[] corners = {
        ScrollPaneConstants.UPPER_RIGHT_CORNER,
        ScrollPaneConstants.UPPER_LEFT_CORNER,
        ScrollPaneConstants.LOWER_RIGHT_CORNER,
        ScrollPaneConstants.LOWER_LEFT_CORNER
    };
    for (String key : corners) {
      Component corner = scrollPane.getCorner(key);
      if (corner != null) {
        corner.setBackground(palette.panelBg);
        if (corner instanceof JComponent jComponent) {
          jComponent.setOpaque(true);
        }
      }
    }
    if (scrollPane.getCorner(ScrollPaneConstants.UPPER_RIGHT_CORNER) == null && scrollPane.getColumnHeader() != null) {
      JPanel filler = new JPanel();
      filler.setOpaque(true);
      filler.setBackground(palette.panelBg);
      filler.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, palette.borderColor));
      scrollPane.setCorner(ScrollPaneConstants.UPPER_RIGHT_CORNER, filler);
    }
  }

  private static void styleTable(JTable table, Palette palette) {
    table.setBackground(palette.listBg);
    table.setForeground(palette.listFg);
    table.setSelectionBackground(palette.selBg);
    table.setSelectionForeground(palette.selFg);
    table.setGridColor(palette.borderColor);
    JTableHeader header = table.getTableHeader();
    if (header != null) {
      styleTableHeader(header, palette);
    }
    wrapTableDefaultRenderer(table, Object.class, palette);
    wrapTableDefaultRenderer(table, String.class, palette);
    wrapTableDefaultRenderer(table, File.class, palette);
    wrapTableDefaultRenderer(table, Date.class, palette);
    wrapTableDefaultRenderer(table, Number.class, palette);
    for (int i = 0; i < table.getColumnCount(); i++) {
      wrapTableDefaultRenderer(table, table.getColumnClass(i), palette);
    }
    TableColumnModel columnModel = table.getColumnModel();
    if (columnModel != null) {
      for (int i = 0; i < columnModel.getColumnCount(); i++) {
        wrapColumnRenderers(columnModel.getColumn(i), palette);
      }
      attachTableColumnListener(table, columnModel, palette);
    }
  }

  private static void styleTableHeader(JTableHeader header, Palette palette) {
    if (!Boolean.TRUE.equals(header.getClientProperty(HEADER_UI_APPLIED_KEY))
        && !(header.getUI() instanceof BasicTableHeaderUI)) {
      header.putClientProperty(HEADER_UI_APPLIED_KEY, Boolean.TRUE);
      header.setUI(new BasicTableHeaderUI());
    }
    header.setOpaque(true);
    header.setBackground(palette.panelBg);
    header.setForeground(palette.labelFg);
    TableCellRenderer defaultRenderer = header.getDefaultRenderer();
    if (!(defaultRenderer instanceof ThemedHeaderCellRenderer)) {
      header.setDefaultRenderer(new ThemedHeaderCellRenderer(defaultRenderer, palette));
    }
    TableColumnModel columnModel = header.getColumnModel();
    if (columnModel != null) {
      for (int i = 0; i < columnModel.getColumnCount(); i++) {
        TableColumn column = columnModel.getColumn(i);
        TableCellRenderer headerRenderer = column.getHeaderRenderer();
        if (headerRenderer != null && !(headerRenderer instanceof ThemedHeaderCellRenderer)) {
          column.setHeaderRenderer(new ThemedHeaderCellRenderer(headerRenderer, palette));
        }
      }
    }
  }

  private static void wrapColumnRenderers(TableColumn column, Palette palette) {
    TableCellRenderer cellRenderer = column.getCellRenderer();
    if (cellRenderer != null && !(cellRenderer instanceof ThemedTableCellRenderer)) {
      column.setCellRenderer(new ThemedTableCellRenderer(cellRenderer, palette));
    }
    TableCellRenderer headerRenderer = column.getHeaderRenderer();
    if (headerRenderer != null && !(headerRenderer instanceof ThemedHeaderCellRenderer)) {
      column.setHeaderRenderer(new ThemedHeaderCellRenderer(headerRenderer, palette));
    }
  }

  private static void attachTableColumnListener(JTable table, TableColumnModel columnModel, Palette palette) {
    if (Boolean.TRUE.equals(table.getClientProperty(TABLE_COLUMN_LISTENER_KEY))) {
      return;
    }
    table.putClientProperty(TABLE_COLUMN_LISTENER_KEY, Boolean.TRUE);
    columnModel.addColumnModelListener(new TableColumnModelListener() {
      @Override
      public void columnAdded(TableColumnModelEvent e) {
        int index = e.getToIndex();
        if (index >= 0 && index < columnModel.getColumnCount()) {
          wrapColumnRenderers(columnModel.getColumn(index), palette);
        }
        int modelIndex = e.getToIndex();
        if (modelIndex >= 0 && modelIndex < table.getColumnCount()) {
          wrapTableDefaultRenderer(table, table.getColumnClass(modelIndex), palette);
        }
      }

      @Override
      public void columnRemoved(TableColumnModelEvent e) {
      }

      @Override
      public void columnMoved(TableColumnModelEvent e) {
      }

      @Override
      public void columnMarginChanged(ChangeEvent e) {
      }

      @Override
      public void columnSelectionChanged(ListSelectionEvent e) {
      }
    });
  }

  private static void wrapTableDefaultRenderer(JTable table, Class<?> columnClass, Palette palette) {
    if (columnClass == null) {
      return;
    }
    TableCellRenderer renderer = table.getDefaultRenderer(columnClass);
    if (renderer != null && !(renderer instanceof ThemedTableCellRenderer)) {
      table.setDefaultRenderer(columnClass, new ThemedTableCellRenderer(renderer, palette));
    }
  }

  private static double luminance(Color color) {
    return (0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue()) / 255.0;
  }

  private record Palette(
      Color panelBg,
      Color labelFg,
      Color disabledFg,
      Color listBg,
      Color listFg,
      Color fieldBg,
      Color fieldFg,
      Color selBg,
      Color selFg,
      Color borderColor) {

    static Palette fromCurrentTheme() {
      Color disabledCandidate = UIManager.getColor("Label.disabledForeground");
      Color disabledFg = (disabledCandidate != null && luminance(disabledCandidate) >= MIN_READABLE_DISABLED_LUMINANCE)
          ? disabledCandidate
          : DEFAULT_DARK_DISABLED_FG;
      return new Palette(
          ThemeColors.panelBackground(),
          ThemeColors.labelForeground(),
          disabledFg,
          ThemeColors.darkSurfaceBackground("List.background", "Tree.background", "Table.background", "TextField.background"),
          ThemeColors.lightTextForeground("List.foreground", "Table.foreground", "Label.foreground"),
          ThemeColors.darkSurfaceBackground("TextField.background", "ComboBox.background", "List.background"),
          ThemeColors.lightTextForeground("TextField.foreground", "ComboBox.foreground", "Label.foreground"),
          ThemeColors.selectionBackground(),
          ThemeColors.selectionForeground(),
          ThemeColors.borderColor());
    }
  }

  private static final class ThemedListCellRenderer implements ListCellRenderer<Object> {
    private final ListCellRenderer<Object> delegate;
    private final Color bg;
    private final Color fg;
    private final Color disabledFg;
    private final Color selBg;
    private final Color selFg;

    private ThemedListCellRenderer(ListCellRenderer<Object> delegate, Color bg, Color fg, Color disabledFg,
                                   Color selBg, Color selFg) {
      this.delegate = delegate;
      this.bg = bg;
      this.fg = fg;
      this.disabledFg = disabledFg;
      this.selBg = selBg;
      this.selFg = selFg;
    }

    @Override
    public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
      Component rendered = delegate != null
          ? delegate.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
          : new JLabel(value != null ? value.toString() : "");
      boolean enabled = rendered.isEnabled();
      rendered.setEnabled(true);
      rendered.setBackground(isSelected ? selBg : bg);
      rendered.setForeground(isSelected ? selFg : (enabled ? fg : disabledFg));
      if (rendered instanceof JComponent jComponent) {
        jComponent.setOpaque(true);
      }
      return rendered;
    }
  }

  private static final class ThemedTableCellRenderer implements TableCellRenderer {
    private final TableCellRenderer delegate;
    private final Palette palette;

    private ThemedTableCellRenderer(TableCellRenderer delegate, Palette palette) {
      this.delegate = delegate;
      this.palette = palette;
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
      Component rendered = delegate.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
      boolean enabled = rendered.isEnabled();
      rendered.setEnabled(true);
      rendered.setBackground(isSelected ? palette.selBg : palette.listBg);
      rendered.setForeground(isSelected ? palette.selFg : (enabled ? palette.listFg : palette.disabledFg));
      if (rendered instanceof JComponent jComponent) {
        jComponent.setOpaque(true);
      }
      return rendered;
    }
  }

  private static final class ThemedHeaderCellRenderer implements TableCellRenderer {
    private final TableCellRenderer delegate;
    private final Palette palette;

    private ThemedHeaderCellRenderer(TableCellRenderer delegate, Palette palette) {
      this.delegate = delegate;
      this.palette = palette;
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
      Component rendered = delegate != null
          ? delegate.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
          : new JLabel(value != null ? value.toString() : "");
      if (rendered instanceof JLabel source) {
        JLabel label = new JLabel(source.getText(), source.getIcon(), source.getHorizontalAlignment());
        label.setHorizontalTextPosition(source.getHorizontalTextPosition());
        label.setFont(source.getFont());
        label.setOpaque(true);
        label.setBackground(palette.panelBg);
        label.setForeground(palette.labelFg);
        label.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 1, palette.borderColor),
            BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        return label;
      }
      rendered.setBackground(palette.panelBg);
      rendered.setForeground(palette.labelFg);
      if (rendered instanceof JComponent jComponent) {
        jComponent.setOpaque(true);
      }
      return rendered;
    }
  }
}
