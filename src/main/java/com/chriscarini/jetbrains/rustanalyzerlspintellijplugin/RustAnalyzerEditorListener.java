package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileEditorManagerEvent;
import com.intellij.openapi.fileEditor.FileEditorManagerListener;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;


/** Tells {@link RustAnalyzerCheckState} when a Rust file is selected, so the check runs for it. */
final class RustAnalyzerEditorListener implements FileEditorManagerListener {

  private final Project project;

  RustAnalyzerEditorListener(@NotNull Project project) {
    this.project = project;
  }

  @Override
  public void selectionChanged(@NotNull FileEditorManagerEvent event) {
    VirtualFile file = event.getNewFile();
    if (file == null || !RustAnalyzerLspServerSupportProvider.isRustFile(file) || project.isDisposed()
        || !RustAnalyzerServers.isRunning(project)) {
      return;
    }
    // Deciding may read rust-analyzer.toml.
    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      if (!project.isDisposed()) {
        RustAnalyzerCheckState.getInstance(project).fileSelected(file);
      }
    });
  }
}
