package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent;
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent;
import java.nio.file.Path;
import java.util.List;
import org.jetbrains.annotations.NotNull;


/**
 * Pushes new configuration to rust-analyzer when the root {@code rust-analyzer.toml} is created, changed, moved or
 * deleted, the way VS Code does when {@code settings.json} changes.
 */
final class RustAnalyzerTomlListener implements BulkFileListener {

  private final Project project;

  RustAnalyzerTomlListener(@NotNull Project project) {
    this.project = project;
  }

  @Override
  public void after(@NotNull List<? extends VFileEvent> events) {
    Path toml = RustAnalyzerClientConfig.rootTomlPath(project);
    if (toml == null) {
      return;
    }
    String tomlPath = FileUtil.toSystemIndependentName(toml.toString());
    for (VFileEvent event : events) {
      if (affects(event, tomlPath)) {
        RustAnalyzerServers.configurationChanged(project);
        return;
      }
    }
  }

  private static boolean affects(@NotNull VFileEvent event, @NotNull String tomlPath) {
    if (FileUtil.pathsEqual(event.getPath(), tomlPath)) {
      return true;
    }
    if (event instanceof VFileMoveEvent move) {
      return FileUtil.pathsEqual(move.getNewPath(), tomlPath);
    }
    if (event instanceof VFilePropertyChangeEvent property && property.isRename()) {
      return FileUtil.pathsEqual(property.getNewPath(), tomlPath);
    }
    return false;
  }
}
