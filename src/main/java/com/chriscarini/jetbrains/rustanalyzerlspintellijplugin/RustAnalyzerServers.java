package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.google.gson.JsonObject;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.lsp.api.LspClient;
import com.intellij.platform.lsp.api.LspClientManager;
import com.intellij.openapi.project.Project;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import kotlin.Unit;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/** Operations on the running rust-analyzer instances of a project. */
final class RustAnalyzerServers {

  private RustAnalyzerServers() {
  }

  static boolean isRunning(@NotNull Project project) {
    return !LspClientManager.getInstance(project).getClients(RustAnalyzerLspServerSupportProvider.class).isEmpty();
  }

  /** The project's rust-analyzer client. There is at most one, because it covers the whole project. */
  static @Nullable LspClient client(@NotNull Project project) {
    return LspClientManager.getInstance(project).getClients(RustAnalyzerLspServerSupportProvider.class).stream()
        .findFirst()
        .orElse(null);
  }

  /** Stops rust-analyzer, then starts it again for open Rust files if it is still enabled. */
  static void restart(@NotNull Project project) {
    LspClientManager.getInstance(project).stopAndRestartClientsIfNeeded(RustAnalyzerLspServerSupportProvider.class);
  }

  /**
   * Runs the check for the package of the file in the selected editor when the check is limited to the saved file's
   * package. rust-analyzer then skips the workspace-wide check it runs once it has loaded the workspace, which would
   * otherwise leave the open package unchecked until a file is saved.
   */
  static void checkSelectedFileIfPackageOnly(@NotNull Project project) {
    if (!RustAnalyzerClientConfig.checksSavedPackageOnly(RustAnalyzerClientConfig.build(project))) {
      return;
    }
    ApplicationManager.getApplication().invokeLater(() -> {
      Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
      VirtualFile file = editor == null ? null : FileDocumentManager.getInstance().getFile(editor.getDocument());
      LspClient client = client(project);
      if (file != null && client != null && RustAnalyzerLspServerSupportProvider.isRustFile(file)) {
        runCheck(client, file);
      }
    }, project.getDisposed());
  }

  /**
   * Runs the check again after a fix edited {@code documents}. The check reads files from disk, so the edited Rust files
   * are saved, and rust-analyzer starts the check when it gets the save. When {@code checkOnSave} is off, the check is
   * started explicitly instead.
   */
  static void checkAfterFix(@NotNull Project project, @NotNull Collection<? extends Document> documents) {
    // After the command that applied the fix, so the save doesn't happen in the middle of it.
    ApplicationManager.getApplication().invokeLater(() -> {
      FileDocumentManager manager = FileDocumentManager.getInstance();
      List<VirtualFile> files = new ArrayList<>();
      for (Document document : documents) {
        VirtualFile file = manager.getFile(document);
        if (file == null || !RustAnalyzerLspServerSupportProvider.isRustFile(file)) {
          continue;
        }
        if (manager.isDocumentUnsaved(document)) {
          manager.saveDocument(document);
        }
        files.add(file);
      }
      LspClient client = client(project);
      if (files.isEmpty() || client == null
          || RustAnalyzerClientConfig.checksOnSave(RustAnalyzerClientConfig.build(project))) {
        return;
      }
      runCheck(client, files.size() == 1 ? files.get(0) : null);
    }, project.getDisposed());
  }

  /** Runs the check for the package of {@code file}, or for the whole workspace when it is {@code null}. */
  private static void runCheck(@NotNull LspClient client, @Nullable VirtualFile file) {
    RustAnalyzerLanguageServer.RunFlycheckParams params =
        new RustAnalyzerLanguageServer.RunFlycheckParams(file == null ? null : client.getDocumentIdentifier(file));
    client.sendNotification(server -> {
      ((RustAnalyzerLanguageServer) server).runFlycheck(params);
      return Unit.INSTANCE;
    });
  }

  /**
   * Tells rust-analyzer that its configuration changed. rust-analyzer ignores the notification's payload and asks for
   * the {@code rust-analyzer} section through {@code workspace/configuration}, which
   * {@link RustAnalyzerLspServerSupportProvider} answers with a freshly built configuration.
   */
  static void configurationChanged(@NotNull Project project) {
    for (LspClient client : LspClientManager.getInstance(project).getClients(RustAnalyzerLspServerSupportProvider.class)) {
      client.sendNotification(server -> {
        server.getWorkspaceService().didChangeConfiguration(new DidChangeConfigurationParams(new JsonObject()));
        return Unit.INSTANCE;
      });
    }
  }
}
