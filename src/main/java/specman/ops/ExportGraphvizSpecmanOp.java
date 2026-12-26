package specman.ops;

import specman.GraphvizExporter;

import java.io.File;
import java.io.IOException;

import static specman.i18n.Messages.i18n;


public class ExportGraphvizSpecmanOp extends AbstractSpecmanOp {

  public ExportGraphvizSpecmanOp(SpecmanOpContext context) {
    super(context);
  }

  public void export() {
    File verzeichnis = getDiagrammDatei() != null ? getDiagrammDatei().getParentFile() : null;
    File selected = context().getHost().chooseSaveFile(
        getScrollPane(), null, verzeichnis, null, true, i18n("msg.filter.graphviz"), "gv");
    if (selected == null) {
      return;
    }
    String filename = selected.getAbsolutePath();
    if (!filename.toLowerCase().endsWith(".gv")) {
      filename += ".gv";
    }
    try {
      new GraphvizExporter(filename).export(getHauptSequenz().generiereSchrittSequenzModel(false));
    }
    catch (IOException e) {
      displayException(e);
    }
  }

}
