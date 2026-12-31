package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.util.Alarm;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;


/**
 * Runs rust-analyzer's check, such as {@code cargo check} or {@code cargo dylint}, after typing stops instead of only on
 * an explicit save.
 *
 * <p>The check reads files from disk, so this saves the edited Rust files once the delay passes. rust-analyzer gets the
 * save notification and runs its check on save, the same as with VS Code's {@code files.autoSave: afterDelay}.
 *
 * <p>Only one check runs at a time. Typing again before the delay passes drops the pending save. Every save restarts
 * rust-analyzer's check, and rust-analyzer kills the running {@code cargo} process group before it starts the new one,
 * so a stale check never keeps running. It also merges saves that arrive within 50 ms into one run.
 */
@Service(Service.Level.PROJECT)
final class RustAnalyzerAutoCheck implements Disposable {

  static final int MIN_DELAY_MILLIS = 200;

  private final Project project;
  private final Alarm alarm;
  /** Edited documents waiting to be saved. Only used on the EDT. */
  private final Set<Document> pending = new LinkedHashSet<>();

  RustAnalyzerAutoCheck(@NotNull Project project) {
    this.project = project;
    this.alarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
  }

  static @NotNull RustAnalyzerAutoCheck getInstance(@NotNull Project project) {
    return project.getService(RustAnalyzerAutoCheck.class);
  }

  /** Called on the EDT after every change to a Rust file in this project. Restarts the delay. */
  void documentChanged(@NotNull Document document) {
    RustAnalyzerSettings.Settings settings = RustAnalyzerSettings.getInstance(project).getState();
    if (!settings.checkWhileTyping || !RustAnalyzerServers.isRunning(project)) {
      return;
    }
    pending.add(document);
    alarm.cancelAllRequests();
    // Non-modal, so nothing is saved while a dialog such as a refactoring preview is open.
    alarm.addRequest(this::saveEditedDocuments, Math.max(MIN_DELAY_MILLIS, settings.checkDelayMillis),
        ModalityState.nonModal());
  }

  private void saveEditedDocuments() {
    List<Document> documents = new ArrayList<>(pending);
    pending.clear();
    FileDocumentManager manager = FileDocumentManager.getInstance();
    for (Document document : documents) {
      if (manager.isDocumentUnsaved(document)) {
        manager.saveDocument(document);
      }
    }
  }

  @Override
  public void dispose() {
    pending.clear();
  }
}
