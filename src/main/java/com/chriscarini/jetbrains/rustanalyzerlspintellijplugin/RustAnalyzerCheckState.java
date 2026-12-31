package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.lsp.api.LspClient;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.WorkDoneProgressKind;
import org.eclipse.lsp4j.WorkDoneProgressNotification;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/**
 * Follows rust-analyzer's check ({@code cargo check} or {@code cargo dylint}), so the check runs for the Rust file you
 * select and fixes are only applied when they match the file.
 *
 * <p>rust-analyzer runs the check when a file is saved, and once at startup, after it has primed its caches. Selecting a
 * file starts nothing, so a file you open would show no warnings until you edit and save it. When a Rust file is
 * selected and no check has covered it since the last change, this asks rust-analyzer to check it. If rust-analyzer is
 * still loading the workspace, or a check is running, the request waits until that finishes. A newer request replaces
 * a waiting one.
 *
 * <p>The fixes rust-analyzer offers from the check carry positions in the file as it was checked. Applying them after
 * the file changed would edit the wrong text, so {@link RustAnalyzerApplyCheckFixesAction} waits, with
 * {@link #afterLatestChangesChecked}, until a check finished after the last change.
 *
 * <p>rust-analyzer reports each check as {@code $/progress} notifications with a {@code rust-analyzer/flycheck/<id>}
 * token, one per Cargo workspace. {@link RustAnalyzerNotificationsHandler} passes them on.
 */
@Service(Service.Level.PROJECT)
final class RustAnalyzerCheckState {

  private static final String CHECK_PROGRESS_TOKEN_PREFIX = "rust-analyzer/flycheck/";
  /** Ends when rust-analyzer has loaded the workspace's files and can tell which package a file belongs to. */
  private static final String ROOTS_SCANNED_PROGRESS_TOKEN = "rustAnalyzer/Roots Scanned";
  private static final long NEVER = -1;
  /** How long a fix waits for the check before it is dropped. A first Dylint run can take minutes. */
  private static final long AFTER_CHECK_TIMEOUT_NANOS = TimeUnit.MINUTES.toNanos(10);

  /** A running check, with the value of {@link #changes} when it started and the file it was started for. */
  private record Run(long startedAt, @Nullable VirtualFile file) {
  }

  private final Project project;

  // The fields below are guarded by this.
  /** Incremented whenever a Rust file of the project changes on disk. */
  private long changes = 0;
  /** The value of {@link #changes} when the last check that ran to the end started. */
  private long checkedChanges = NEVER;
  /** The value of {@link #changes} when the last check of the whole workspace that ran to the end started. */
  private long workspaceCheckedChanges = NEVER;
  /** For each file, the value of {@link #changes} when the last check that ran to the end for it started. */
  private final Map<VirtualFile, Long> fileCheckedChanges = new HashMap<>();
  /** Running checks, by progress token. */
  private final Map<String, Run> running = new HashMap<>();
  /** The file the next check is for: the last one saved, or the one the plugin asked rust-analyzer to check. */
  private @Nullable VirtualFile nextCheckFile;
  /** A selected file that is waiting for rust-analyzer to finish loading, or for the running check to end. */
  private @Nullable VirtualFile waitingFile;
  /** Whether rust-analyzer has loaded the workspace since it started. */
  private boolean ready = false;
  /** Whether the check covers only the saved file's package, or {@code null} when not known yet. */
  private @Nullable Boolean packageOnly;
  /** Runs once a check finishes for the latest changes, unless that takes until {@link #afterCheckDeadline}. */
  private @Nullable Runnable afterCheck;
  private long afterCheckDeadline;

  RustAnalyzerCheckState(@NotNull Project project) {
    this.project = project;
  }

  static @NotNull RustAnalyzerCheckState getInstance(@NotNull Project project) {
    return project.getService(RustAnalyzerCheckState.class);
  }

  /** Whether no check is running and a check finished after the last change to a Rust file. */
  synchronized boolean latestChangesChecked() {
    return running.isEmpty() && checkedChanges == changes;
  }

  /** Called when a Rust file of the project changes on disk, such as when it is saved. */
  synchronized void rustFileChanged(@NotNull VirtualFile file) {
    changes++;
    nextCheckFile = file;
  }

  /** Called when rust-analyzer's configuration may have changed. */
  synchronized void configurationChanged() {
    packageOnly = null;
  }

  /** Forgets everything about a previous rust-analyzer process, whose checks never reported their end. */
  synchronized void serverStarted() {
    running.clear();
    checkedChanges = NEVER;
    workspaceCheckedChanges = NEVER;
    fileCheckedChanges.clear();
    nextCheckFile = null;
    waitingFile = null;
    ready = false;
    packageOnly = null;
    afterCheck = null;
  }

  /**
   * Runs {@code callback} once no check is running and a check finished after the last change, right away if that's
   * already so. It replaces a callback that is still waiting.
   */
  void afterLatestChangesChecked(@NotNull Runnable callback) {
    synchronized (this) {
      if (!latestChangesChecked()) {
        afterCheck = callback;
        afterCheckDeadline = System.nanoTime() + AFTER_CHECK_TIMEOUT_NANOS;
        return;
      }
    }
    callback.run();
  }

  /** Asks rust-analyzer to check {@code file}, unless a running check started after the last change. */
  void requestCheck(@NotNull VirtualFile file) {
    synchronized (this) {
      if (running.values().stream().anyMatch(run -> run.startedAt() == changes)) {
        return;
      }
      waitingFile = file;
    }
    startWaitingCheck();
  }

  /**
   * Called when a Rust file is selected in an editor, off the EDT. Asks rust-analyzer to check it unless a check
   * already covered it since the last change.
   */
  void fileSelected(@NotNull VirtualFile file) {
    boolean packageOnly = isPackageOnly();
    synchronized (this) {
      Long fileChecked = fileCheckedChanges.get(file);
      boolean upToDate = packageOnly
          ? fileChecked != null && fileChecked == changes
          : workspaceCheckedChanges == changes;
      if (upToDate) {
        return;
      }
      waitingFile = file;
    }
    startWaitingCheck();
  }

  /** Called for every {@code $/progress} notification from rust-analyzer. */
  void progress(@NotNull ProgressParams params) {
    if (params.getToken() == null || !params.getToken().isLeft() || params.getValue() == null
        || !params.getValue().isLeft()) {
      return;
    }
    String token = params.getToken().getLeft();
    WorkDoneProgressNotification notification = params.getValue().getLeft();
    if (token == null || notification == null) {
      return;
    }
    if (ROOTS_SCANNED_PROGRESS_TOKEN.equals(token) && notification.getKind() == WorkDoneProgressKind.end) {
      boolean firstLoad;
      synchronized (this) {
        firstLoad = !ready;
        ready = true;
      }
      if (firstLoad) {
        // The editors that were open when the project opened were selected before rust-analyzer started.
        selectSelectedEditorFile();
      }
      startWaitingCheck();
      return;
    }
    if (!token.startsWith(CHECK_PROGRESS_TOKEN_PREFIX)) {
      return;
    }
    if (notification.getKind() == WorkDoneProgressKind.begin) {
      synchronized (this) {
        running.put(token, new Run(changes, nextCheckFile));
        nextCheckFile = null;
      }
    } else if (notification.getKind() == WorkDoneProgressKind.end) {
      checkEnded(token);
      runAfterCheck();
      startWaitingCheck();
    }
  }

  private void checkEnded(@NotNull String token) {
    boolean packageOnly = isPackageOnly();
    synchronized (this) {
      Run run = running.remove(token);
      // A check that started before the last change describes older files.
      if (run == null || run.startedAt() != changes) {
        return;
      }
      checkedChanges = run.startedAt();
      if (!packageOnly) {
        workspaceCheckedChanges = run.startedAt();
      }
      if (run.file() != null) {
        fileCheckedChanges.put(run.file(), run.startedAt());
      }
    }
  }

  private void runAfterCheck() {
    Runnable callback;
    synchronized (this) {
      if (afterCheck == null || !latestChangesChecked()) {
        return;
      }
      callback = afterCheck;
      afterCheck = null;
      if (System.nanoTime() - afterCheckDeadline > 0) {
        return;
      }
    }
    callback.run();
  }

  /** Asks rust-analyzer to check the waiting file once it has loaded the workspace and no check is running. */
  private void startWaitingCheck() {
    VirtualFile file;
    synchronized (this) {
      if (!ready || !running.isEmpty() || waitingFile == null) {
        return;
      }
      file = waitingFile;
      waitingFile = null;
      nextCheckFile = file;
    }
    LspClient client = RustAnalyzerServers.client(project);
    if (client != null) {
      RustAnalyzerServers.runCheck(client, file);
    }
  }

  private void selectSelectedEditorFile() {
    ApplicationManager.getApplication().invokeLater(() -> {
      Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
      VirtualFile file = editor == null ? null : FileDocumentManager.getInstance().getFile(editor.getDocument());
      if (file != null && RustAnalyzerLspServerSupportProvider.isRustFile(file)) {
        ApplicationManager.getApplication().executeOnPooledThread(() -> fileSelected(file));
      }
    }, project.getDisposed());
  }

  /** Reads {@code rust-analyzer.toml} the first time after a change, outside the lock. */
  private boolean isPackageOnly() {
    Boolean known;
    synchronized (this) {
      known = packageOnly;
    }
    if (known != null) {
      return known;
    }
    boolean computed = RustAnalyzerClientConfig.checksSavedPackageOnly(RustAnalyzerClientConfig.build(project));
    synchronized (this) {
      packageOnly = computed;
    }
    return computed;
  }
}
