package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.services.JsonNotification;
import org.eclipse.lsp4j.services.LanguageServer;
import org.jetbrains.annotations.Nullable;


/** rust-analyzer's extensions to the protocol that the plugin uses. */
public interface RustAnalyzerLanguageServer extends LanguageServer {

  /**
   * Runs the check for the package of {@code textDocument}, or for the whole workspace when it is {@code null}, the
   * same as saving the file.
   */
  @JsonNotification("rust-analyzer/runFlycheck")
  void runFlycheck(RunFlycheckParams params);

  final class RunFlycheckParams {
    private final @Nullable TextDocumentIdentifier textDocument;

    public RunFlycheckParams(@Nullable TextDocumentIdentifier textDocument) {
      this.textDocument = textDocument;
    }

    public @Nullable TextDocumentIdentifier getTextDocument() {
      return textDocument;
    }
  }
}
