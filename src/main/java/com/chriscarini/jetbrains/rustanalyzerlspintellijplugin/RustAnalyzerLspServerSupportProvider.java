package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.ide.plugins.PluginManager;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.lsp.api.Lsp4jClient;
import com.intellij.platform.lsp.api.LspClient;
import com.intellij.platform.lsp.api.LspIntegrationProvider;
import com.intellij.platform.lsp.api.LspServerNotificationsHandler;
import com.intellij.platform.lsp.api.ProjectWideLspClientDescriptor;
import com.intellij.platform.lsp.api.customization.*;
import java.util.Objects;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.services.LanguageServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


class RustAnalyzerLspServerSupportProvider implements LspIntegrationProvider {

  public static final String RUST_EXTENSION = "rs";

  @Override
  public void fileOpened(@NotNull Project project, @NotNull VirtualFile virtualFile,
      @NotNull LspIntegrationProvider.LspClientStarter clientStarter) {
    if (RustAnalyzerSettings.getInstance(project).getState().enabled && isRustFile(virtualFile)) {
      clientStarter.ensureClientStarted(new RustAnalyzerLspServerDescriptor(project));
    }
  }

  private static class RustAnalyzerLspServerDescriptor extends ProjectWideLspClientDescriptor {

    private final boolean diagnosticsOnly;

    public RustAnalyzerLspServerDescriptor(@NotNull Project project) {
      super(project, "rust-analyzer");
      diagnosticsOnly = RustAnalyzerSettings.getInstance(project).getState().diagnosticsOnlyWithJetBrainsRust
          && isJBRustPluginEnabled();
    }

    @Override
    public boolean isSupportedFile(@NotNull VirtualFile virtualFile) {
      return isRustFile(virtualFile);
    }

    @NotNull
    @Override
    public GeneralCommandLine createCommandLine() throws ExecutionException {
      // For a WSL project, the executable and work directory are converted to paths inside WSL, and the LSP client starts
      // the process there.
      GeneralCommandLine commandLine = new GeneralCommandLine(RustAnalyzerExecutable.find(getProject()));
      String basePath = getProject().getBasePath();
      if (basePath != null) {
        commandLine.setWorkDirectory(basePath);
      }
      return commandLine;
    }

    @Override
    public @NotNull Object createInitializationOptions() {
      return RustAnalyzerClientConfig.build(getProject());
    }

    /** Answers rust-analyzer's {@code workspace/configuration} request, which it sends after every configuration change. */
    @Override
    public @Nullable Object getWorkspaceConfiguration(@NotNull ConfigurationItem item) {
      return RustAnalyzerClientConfig.SECTION.equals(item.getSection())
          ? RustAnalyzerClientConfig.build(getProject())
          : null;
    }

    /** Lets {@link RustAnalyzerCheckState} follow the progress of rust-analyzer's check. */
    @Override
    public @NotNull Lsp4jClient createLsp4jClient(@NotNull LspServerNotificationsHandler handler) {
      RustAnalyzerCheckState state = RustAnalyzerCheckState.getInstance(getProject());
      state.serverStarted();
      return new Lsp4jClient(new RustAnalyzerNotificationsHandler(handler, state));
    }

    @Override
    public @NotNull Class<? extends LanguageServer> getLsp4jServerClass() {
      return RustAnalyzerLanguageServer.class;
    }

    @Override
    public @NotNull LspCustomization getLspCustomization() {
      return diagnosticsOnly ? DiagnosticsOnlyCustomization.INSTANCE : FullCustomization.INSTANCE;
    }
  }

  /** Makes rust-analyzer's quick fixes run the check again once they are applied. */
  private static class RecheckingCodeActions extends LspCodeActionsSupport {
    @Override
    public @NotNull LspIntentionAction createQuickFix(@NotNull LspClient client, @NotNull CodeAction codeAction) {
      return new RustAnalyzerQuickFix(client, codeAction);
    }
  }

  /** Every rust-analyzer feature, for when the JetBrains Rust plugin isn't handling them. */
  private static final class FullCustomization extends LspCustomization {

    static final FullCustomization INSTANCE = new FullCustomization();

    private static final LspCodeActionsCustomizer CODE_ACTIONS = new RecheckingCodeActions();

    @Override
    public @NotNull LspCodeActionsCustomizer getCodeActionsCustomizer() {
      return CODE_ACTIONS;
    }
  }

  /**
   * Leaves editing features to the JetBrains Rust plugin and keeps rust-analyzer's diagnostics, including check-on-save
   * results such as Dylint lints, along with their quick fixes.
   */
  private static final class DiagnosticsOnlyCustomization extends LspCustomization {

    static final DiagnosticsOnlyCustomization INSTANCE = new DiagnosticsOnlyCustomization();

    private static final LspCodeActionsCustomizer QUICK_FIXES_ONLY = new RecheckingCodeActions() {
      @Override
      public boolean getIntentionActionsSupport() {
        return false;
      }

      @Override
      public boolean getInlineRefactoringSupport() {
        return false;
      }

      @Override
      public boolean getExtractRefactoringSupport() {
        return false;
      }
    };

    @Override
    public @NotNull LspCodeActionsCustomizer getCodeActionsCustomizer() {
      return QUICK_FIXES_ONLY;
    }

    @Override
    public @NotNull LspGoToDefinitionCustomizer getGoToDefinitionCustomizer() {
      return LspGoToDefinitionDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspGoToTypeDefinitionCustomizer getGoToTypeDefinitionCustomizer() {
      return LspGoToTypeDefinitionDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspGoToImplementationCustomizer getGoToImplementationCustomizer() {
      return LspGoToImplementationDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspHoverCustomizer getHoverCustomizer() {
      return LspHoverDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspCompletionCustomizer getCompletionCustomizer() {
      return LspCompletionDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspSemanticTokensCustomizer getSemanticTokensCustomizer() {
      return LspSemanticTokensDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspFormattingCustomizer getFormattingCustomizer() {
      return LspFormattingDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspOnTypeFormattingCustomizer getOnTypeFormattingCustomizer() {
      return LspOnTypeFormattingDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspFindReferencesCustomizer getFindReferencesCustomizer() {
      return LspFindReferencesDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspOptimizeImportsCustomizer getOptimizeImportsCustomizer() {
      return LspOptimizeImportsDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspDocumentColorCustomizer getDocumentColorCustomizer() {
      return LspDocumentColorDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspDocumentLinkCustomizer getDocumentLinkCustomizer() {
      return LspDocumentLinkDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspFoldingRangeCustomizer getFoldingRangeCustomizer() {
      return LspFoldingRangeDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspInlayHintCustomizer getInlayHintCustomizer() {
      return LspInlayHintDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspDocumentHighlightsCustomizer getDocumentHighlightsCustomizer() {
      return LspDocumentHighlightsDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspSignatureHelpCustomizer getSignatureHelpCustomizer() {
      return LspSignatureHelpDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspDocumentSymbolCustomizer getDocumentSymbolCustomizer() {
      return LspDocumentSymbolDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspWorkspaceSymbolCustomizer getWorkspaceSymbolCustomizer() {
      return LspWorkspaceSymbolDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspCallHierarchyCustomizer getCallHierarchyCustomizer() {
      return LspCallHierarchyDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspTypeHierarchyCustomizer getTypeHierarchyCustomizer() {
      return LspTypeHierarchyDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspSelectionRangeCustomizer getSelectionRangeCustomizer() {
      return LspSelectionRangeDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspCodeLensCustomizer getCodeLensCustomizer() {
      return LspCodeLensDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspInheritanceMarkersCustomizer getInheritanceMarkersCustomizer() {
      return LspInheritanceMarkersDisabled.INSTANCE;
    }

    @Override
    public @NotNull LspRenameCustomizer getRenameCustomizer() {
      return LspRenameDisabled.INSTANCE;
    }
  }

  static boolean isRustFile(@NotNull VirtualFile virtualFile) {
    return Objects.equals(virtualFile.getExtension(), RUST_EXTENSION);
  }

  private static boolean isJBRustPluginEnabled() {
    final PluginId jbRustPluginId = PluginId.getId("com.jetbrains.rust");
    if (!PluginManager.isPluginInstalled(jbRustPluginId)) {
      return false;
    }
    boolean jbRustPluginLoaded = PluginManagerCore.isLoaded(jbRustPluginId);
    boolean jbRustPluginEnabled = !PluginManagerCore.isDisabled(jbRustPluginId);
    return jbRustPluginLoaded && jbRustPluginEnabled;
  }
}
