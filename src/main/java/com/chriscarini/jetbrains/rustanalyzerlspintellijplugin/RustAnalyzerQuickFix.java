package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.codeInsight.intention.preview.IntentionPreviewUtils;
import com.intellij.openapi.editor.Document;
import com.intellij.platform.lsp.api.LspClient;
import com.intellij.platform.lsp.api.customization.LspIntentionAction;
import java.util.Map;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.jetbrains.annotations.NotNull;


/**
 * A rust-analyzer quick fix that runs the check again once it is applied. Without that, the check's warnings and fixes
 * describe the file as it was before the fix until the next save.
 */
final class RustAnalyzerQuickFix extends LspIntentionAction {

  RustAnalyzerQuickFix(@NotNull LspClient client, @NotNull CodeAction codeAction) {
    super(client, codeAction);
  }

  @Override
  protected void applyWorkspaceEdit(@NotNull WorkspaceEdit edit, @NotNull Map<String, ? extends Document> documents) {
    super.applyWorkspaceEdit(edit, documents);
    // The preview applies the edit to copies of the documents.
    if (!IntentionPreviewUtils.isIntentionPreviewActive()) {
      RustAnalyzerServers.checkAfterFix(getLspClient().getProject(), documents.values());
    }
  }
}
