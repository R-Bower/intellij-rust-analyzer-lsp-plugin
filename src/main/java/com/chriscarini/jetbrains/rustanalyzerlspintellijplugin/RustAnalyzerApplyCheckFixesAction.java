package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.codeInsight.hint.HintManager;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.lsp.api.LspClient;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionContext;
import org.eclipse.lsp4j.CodeActionKind;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ResourceOperation;
import org.eclipse.lsp4j.SnippetTextEdit;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/**
 * Applies every fix from rust-analyzer's last check, such as {@code cargo dylint}, to the current Rust file in one
 * undoable step.
 *
 * <p>rust-analyzer stores the suggestions that come with the check's warnings as quick fixes, and marks a fix as
 * preferred when every part of it is machine-applicable. This action asks for code actions over the whole file with
 * only the {@code source.fixAll} kind. rust-analyzer maps no assists or native diagnostic fixes to that kind, but still
 * returns the check's fixes, so every action in the reply is a check fix. By default only preferred fixes are applied.
 * {@link RustAnalyzerSettings.Settings#applyMaybeIncorrectFixes} also applies the rest, which rustc marks "maybe
 * incorrect" or leaves unmarked. rust-analyzer offers no fix for suggestions with placeholders.
 */
public final class RustAnalyzerApplyCheckFixesAction extends AnAction implements DumbAware {

  private static final String TITLE = "Apply Check Fixes";
  static final String MAYBE_INCORRECT_SETTING = "Also apply fixes marked \"maybe incorrect\"";

  @Override
  public @NotNull ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.BGT;
  }

  @Override
  public void update(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    Editor editor = e.getData(CommonDataKeys.EDITOR);
    VirtualFile file = editor == null ? null : FileDocumentManager.getInstance().getFile(editor.getDocument());
    e.getPresentation().setEnabledAndVisible(project != null && file != null
        && RustAnalyzerLspServerSupportProvider.isRustFile(file) && RustAnalyzerServers.isRunning(project));
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    Editor editor = e.getData(CommonDataKeys.EDITOR);
    if (project == null || editor == null) {
      return;
    }
    FileDocumentManager manager = FileDocumentManager.getInstance();
    Document document = editor.getDocument();
    VirtualFile file = manager.getFile(document);
    LspClient client = RustAnalyzerServers.client(project);
    if (file == null || client == null) {
      HintManager.getInstance().showErrorHint(editor, "rust-analyzer isn't running.");
      return;
    }
    RustAnalyzerCheckState state = RustAnalyzerCheckState.getInstance(project);
    boolean unsaved = manager.isDocumentUnsaved(document);
    if (unsaved || !state.latestChangesChecked()) {
      checkThenApply(project, editor, file, state, unsaved);
      return;
    }
    requestFixes(project, editor, file, client);
  }

  /**
   * The fixes from the last check would edit the wrong text, so this saves the file, runs the check and applies the
   * fixes once it finishes. Nothing is applied if the file changes before then.
   */
  private static void checkThenApply(@NotNull Project project, @NotNull Editor editor, @NotNull VirtualFile file,
      @NotNull RustAnalyzerCheckState state, boolean unsaved) {
    Document document = editor.getDocument();
    if (unsaved) {
      FileDocumentManager.getInstance().saveDocument(document);
    }
    long modificationStamp = document.getModificationStamp();
    HintManager.getInstance().showInformationHint(editor,
        "Checking the file. Its fixes are applied when rust-analyzer's check finishes.");
    state.afterLatestChangesChecked(() -> ApplicationManager.getApplication().invokeLater(() -> {
      LspClient client = RustAnalyzerServers.client(project);
      if (client != null && !editor.isDisposed() && document.getModificationStamp() == modificationStamp) {
        requestFixes(project, editor, file, client);
      }
    }, project.getDisposed()));
    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      // Saving already started the check, unless checkOnSave is off.
      if (!unsaved || !RustAnalyzerClientConfig.checksOnSave(RustAnalyzerClientConfig.build(project))) {
        state.requestCheck(file);
      }
    });
  }

  private static void requestFixes(@NotNull Project project, @NotNull Editor editor, @NotNull VirtualFile file,
      @NotNull LspClient client) {
    Document document = editor.getDocument();
    long modificationStamp = document.getModificationStamp();
    CodeActionParams params = new CodeActionParams(client.getDocumentIdentifier(file), wholeDocument(document),
        new CodeActionContext(List.of(), List.of(CodeActionKind.SourceFixAll)));

    new Task.Backgroundable(project, "Requesting fixes from rust-analyzer", true) {
      private @Nullable List<Either<Command, CodeAction>> actions;

      @Override
      public void run(@NotNull ProgressIndicator indicator) {
        actions = client.sendRequestSync(LspClient.DEFAULT_REQUEST_TIMEOUT_MS,
            server -> server.getTextDocumentService().codeAction(params));
      }

      @Override
      public void onSuccess() {
        if (editor.isDisposed()) {
          return;
        }
        if (document.getModificationStamp() != modificationStamp) {
          HintManager.getInstance().showInformationHint(editor, "The file changed. No fixes were applied.");
          return;
        }
        apply(project, editor, client, file, actions == null ? List.of() : actions);
      }
    }.queue();
  }

  private static void apply(@NotNull Project project, @NotNull Editor editor, @NotNull LspClient client,
      @NotNull VirtualFile file, @NotNull List<Either<Command, CodeAction>> actions) {
    Document document = editor.getDocument();
    boolean includeMaybeIncorrect = RustAnalyzerSettings.getInstance(project).getState().applyMaybeIncorrectFixes;
    List<Edit> accepted = new ArrayList<>();
    int applied = 0;
    int skipped = 0;
    // The same suggestion can come with more than one warning, so these are counted once each.
    Set<List<Edit>> maybeIncorrect = new HashSet<>();
    for (Either<Command, CodeAction> item : actions) {
      if (item == null || !item.isRight()) {
        continue;
      }
      CodeAction action = item.getRight();
      // A command would need the server to run it, so only plain edits are applied.
      if (action.getCommand() != null) {
        continue;
      }
      List<Edit> edits = editsInFile(action.getEdit(), client, file, document);
      if (edits == null || edits.isEmpty()) {
        continue;
      }
      if (!includeMaybeIncorrect && !Boolean.TRUE.equals(action.getIsPreferred())) {
        maybeIncorrect.add(edits);
        continue;
      }
      // The same suggestion can come with more than one warning.
      if (accepted.containsAll(edits)) {
        continue;
      }
      if (overlapsAny(edits, accepted)) {
        skipped++;
        continue;
      }
      accepted.addAll(edits);
      applied++;
    }

    if (accepted.isEmpty()) {
      String message;
      if (skipped > 0) {
        message = "The fixes overlap. None were applied.";
      } else if (!maybeIncorrect.isEmpty()) {
        message = maybeIncorrect.size() + (maybeIncorrect.size() == 1 ? " fix is" : " fixes are")
            + " marked \"maybe incorrect\". To apply them too, turn on \"" + MAYBE_INCORRECT_SETTING
            + "\" in Settings | Languages & Frameworks | rust-analyzer.";
      } else {
        message = "No fixes from the last check in this file.";
      }
      HintManager.getInstance().showInformationHint(editor, message);
      return;
    }

    accepted.sort(Comparator.comparingInt(Edit::start).reversed());
    WriteCommandAction.runWriteCommandAction(project, TITLE, null, () -> {
      for (Edit edit : accepted) {
        document.replaceString(edit.start(), edit.end(), edit.text());
      }
    });
    RustAnalyzerServers.checkAfterFix(project, List.of(document));

    String message = "Applied " + applied + (applied == 1 ? " fix." : " fixes.");
    if (skipped > 0) {
      message += " Skipped " + skipped + " that overlap. Run this again after the next check.";
    }
    if (!maybeIncorrect.isEmpty()) {
      message += " Skipped " + maybeIncorrect.size() + " marked \"maybe incorrect\".";
    }
    HintManager.getInstance().showInformationHint(editor, message);
  }

  /**
   * Returns the edits of {@code edit} as offsets in {@code document}, or {@code null} when it also changes other files,
   * creates, renames or deletes files, or uses snippets.
   */
  private static @Nullable List<Edit> editsInFile(@Nullable WorkspaceEdit edit, @NotNull LspClient client,
      @NotNull VirtualFile file, @NotNull Document document) {
    if (edit == null) {
      return null;
    }
    List<TextEdit> textEdits = new ArrayList<>();
    if (edit.getChanges() != null) {
      for (Map.Entry<String, List<TextEdit>> entry : edit.getChanges().entrySet()) {
        if (!file.equals(client.getDescriptor().findFileByUri(entry.getKey()))) {
          return null;
        }
        textEdits.addAll(entry.getValue());
      }
    }
    if (edit.getDocumentChanges() != null) {
      for (Either<TextDocumentEdit, ResourceOperation> change : edit.getDocumentChanges()) {
        if (!change.isLeft()) {
          return null;
        }
        TextDocumentEdit documentEdit = change.getLeft();
        if (!file.equals(client.getDescriptor().findFileByUri(documentEdit.getTextDocument().getUri()))) {
          return null;
        }
        for (Either<TextEdit, SnippetTextEdit> textEdit : documentEdit.getEdits()) {
          if (!textEdit.isLeft()) {
            return null;
          }
          textEdits.add(textEdit.getLeft());
        }
      }
    }

    List<Edit> edits = new ArrayList<>();
    for (TextEdit textEdit : textEdits) {
      Edit converted = new Edit(offset(document, textEdit.getRange().getStart()),
          offset(document, textEdit.getRange().getEnd()), textEdit.getNewText());
      if (converted.start() > converted.end() || edits.stream().anyMatch(other -> conflict(converted, other))) {
        return null;
      }
      edits.add(converted);
    }
    return edits;
  }

  /** Whether two edits of the same fix overlap or start at the same place, which makes their order ambiguous. */
  private static boolean conflict(@NotNull Edit a, @NotNull Edit b) {
    return a.start() == b.start() || (a.start() < b.end() && b.start() < a.end());
  }

  /** Between different fixes, edits that only touch also count as overlapping, to stay on the safe side. */
  private static boolean overlapsAny(@NotNull List<Edit> edits, @NotNull List<Edit> others) {
    for (Edit edit : edits) {
      for (Edit other : others) {
        if (edit.start() <= other.end() && other.start() <= edit.end()) {
          return true;
        }
      }
    }
    return false;
  }

  /** Converts an LSP position, in UTF-16 code units like Java strings, to an offset in {@code document}. */
  private static int offset(@NotNull Document document, @NotNull Position position) {
    if (position.getLine() >= document.getLineCount()) {
      return document.getTextLength();
    }
    int lineStart = document.getLineStartOffset(position.getLine());
    int lineEnd = document.getLineEndOffset(position.getLine());
    return Math.min(lineStart + position.getCharacter(), lineEnd);
  }

  private static @NotNull Range wholeDocument(@NotNull Document document) {
    int lastLine = Math.max(0, document.getLineCount() - 1);
    int lastLineLength = document.getLineCount() == 0
        ? 0
        : document.getLineEndOffset(lastLine) - document.getLineStartOffset(lastLine);
    return new Range(new Position(0, 0), new Position(lastLine, lastLineLength));
  }

  private record Edit(int start, int end, @NotNull String text) {
  }
}
