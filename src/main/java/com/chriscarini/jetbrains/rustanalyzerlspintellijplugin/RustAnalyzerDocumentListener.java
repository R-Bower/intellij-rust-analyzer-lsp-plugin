package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectLocator;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;


/** Forwards edits of Rust files to {@link RustAnalyzerAutoCheck} for the project the file belongs to. */
final class RustAnalyzerDocumentListener implements DocumentListener {

  @Override
  public void documentChanged(@NotNull DocumentEvent event) {
    Document document = event.getDocument();
    VirtualFile file = FileDocumentManager.getInstance().getFile(document);
    if (file == null || !RustAnalyzerLspServerSupportProvider.isRustFile(file)) {
      return;
    }
    Project project = ProjectLocator.getInstance().guessProjectForFile(file);
    if (project == null || project.isDisposed()) {
      return;
    }
    RustAnalyzerAutoCheck.getInstance(project).documentChanged(document);
  }
}
