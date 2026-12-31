package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import java.util.List;
import org.jetbrains.annotations.NotNull;


/**
 * Records changes to the project's Rust files on disk, from saves in the IDE and from other tools, so
 * {@link RustAnalyzerCheckState} knows when the last check is out of date.
 */
final class RustAnalyzerRustFileListener implements BulkFileListener {

  private final Project project;

  RustAnalyzerRustFileListener(@NotNull Project project) {
    this.project = project;
  }

  @Override
  public void after(@NotNull List<? extends VFileEvent> events) {
    if (project.isDisposed()) {
      return;
    }
    ProjectFileIndex index = ProjectFileIndex.getInstance(project);
    for (VFileEvent event : events) {
      if (event instanceof VFileContentChangeEvent change) {
        VirtualFile file = change.getFile();
        if (RustAnalyzerLspServerSupportProvider.isRustFile(file) && index.isInContent(file)) {
          RustAnalyzerCheckState.getInstance(project).rustFileChanged(file);
          return;
        }
      }
    }
  }
}
