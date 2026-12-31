package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.components.Service;
import com.intellij.openapi.project.Project;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.WorkDoneProgressKind;
import org.eclipse.lsp4j.WorkDoneProgressNotification;
import org.jetbrains.annotations.NotNull;


/**
 * Tracks whether rust-analyzer's check ({@code cargo check} or {@code cargo dylint}) has finished since the Rust files
 * of the project last changed on disk.
 *
 * <p>The fixes rust-analyzer offers from the check carry positions in the file as it was checked. Applying them after
 * the file changed would edit the wrong text, so {@link RustAnalyzerApplyCheckFixesAction} only runs when this reports
 * that the latest changes were checked.
 *
 * <p>rust-analyzer reports each check as {@code $/progress} notifications with a {@code rust-analyzer/flycheck/<id>}
 * token, one per Cargo workspace. {@link RustAnalyzerNotificationsHandler} passes them on.
 */
@Service(Service.Level.PROJECT)
final class RustAnalyzerCheckState {

  private static final String CHECK_PROGRESS_TOKEN_PREFIX = "rust-analyzer/flycheck/";
  /**
   * rust-analyzer runs its workspace-wide check once this finishes, unless the check is limited to the saved file's
   * package.
   */
  private static final String CACHE_PRIMING_PROGRESS_TOKEN = "rustAnalyzer/cachePriming";

  private final Project project;

  /** Incremented whenever a Rust file of the project changes on disk. */
  private final AtomicLong changes = new AtomicLong();
  /** The value of {@link #changes} when the last complete check started. */
  private volatile long checkedChanges = 0;
  /** Running checks, by progress token, with the value of {@link #changes} when each started. */
  private final Map<String, Long> running = new ConcurrentHashMap<>();

  RustAnalyzerCheckState(@NotNull Project project) {
    this.project = project;
  }

  static @NotNull RustAnalyzerCheckState getInstance(@NotNull Project project) {
    return project.getService(RustAnalyzerCheckState.class);
  }

  /** Whether no check is running and a check finished after the last change to a Rust file. */
  boolean latestChangesChecked() {
    return running.isEmpty() && checkedChanges == changes.get();
  }

  void rustFilesChanged() {
    changes.incrementAndGet();
  }

  /** Forgets checks of a previous rust-analyzer process, which never reported their end. */
  void serverStarted() {
    running.clear();
  }

  /** Called for every {@code $/progress} notification from rust-analyzer. */
  void progress(@NotNull ProgressParams params) {
    if (params.getToken() == null || !params.getToken().isLeft() || params.getValue() == null
        || !params.getValue().isLeft()) {
      return;
    }
    String token = params.getToken().getLeft();
    WorkDoneProgressNotification notification = params.getValue().getLeft();
    if (CACHE_PRIMING_PROGRESS_TOKEN.equals(token) && notification.getKind() == WorkDoneProgressKind.end) {
      RustAnalyzerServers.checkSelectedFileIfPackageOnly(project);
      return;
    }
    if (token == null || !token.startsWith(CHECK_PROGRESS_TOKEN_PREFIX)) {
      return;
    }
    if (notification.getKind() == WorkDoneProgressKind.begin) {
      running.put(token, changes.get());
    } else if (notification.getKind() == WorkDoneProgressKind.end) {
      Long startedAt = running.remove(token);
      if (startedAt != null && startedAt == changes.get()) {
        checkedChanges = startedAt;
      }
    }
  }
}
