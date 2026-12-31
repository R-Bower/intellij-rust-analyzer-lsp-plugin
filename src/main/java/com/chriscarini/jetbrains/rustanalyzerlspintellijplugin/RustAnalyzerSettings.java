package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.project.Project;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;


/**
 * Per-project, per-user settings for the rust-analyzer integration. Stored in the workspace file because the server path
 * is machine specific. Shared, project-wide rust-analyzer configuration belongs in {@code rust-analyzer.toml}.
 */
@Service(Service.Level.PROJECT)
@State(name = "RustAnalyzerLspSettings", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class RustAnalyzerSettings implements PersistentStateComponent<RustAnalyzerSettings.Settings> {

  public static final class Settings {
    /** Start rust-analyzer when a Rust file is opened. */
    public boolean enabled = true;
    /** Path to the rust-analyzer executable. Empty means search PATH and the usual install locations. */
    public String serverPath = "";
    /** While the JetBrains Rust plugin is enabled, use rust-analyzer only for diagnostics. */
    public boolean diagnosticsOnlyWithJetBrainsRust = true;
    /** Replace rust-analyzer's check command with {@code cargo dylint}. */
    public boolean runDylint = false;
    /** Arguments passed to {@code cargo dylint} before {@code --}. */
    public String dylintArguments = "--all";
    /** Save edited Rust files after typing stops, so rust-analyzer runs its check without an explicit save. */
    public boolean checkWhileTyping = false;
    /** How long typing has to stop before the check runs. */
    public int checkDelayMillis = 1000;
    /** Check only the Cargo package of the saved file instead of the whole workspace. */
    public boolean checkSavedPackageOnly = false;
    /** Let Apply Check Fixes in File also apply suggestions that rustc marks "maybe incorrect". */
    public boolean applyMaybeIncorrectFixes = false;

    public Settings copy() {
      Settings copy = new Settings();
      copy.enabled = enabled;
      copy.serverPath = serverPath;
      copy.diagnosticsOnlyWithJetBrainsRust = diagnosticsOnlyWithJetBrainsRust;
      copy.runDylint = runDylint;
      copy.dylintArguments = dylintArguments;
      copy.checkWhileTyping = checkWhileTyping;
      copy.checkDelayMillis = checkDelayMillis;
      copy.checkSavedPackageOnly = checkSavedPackageOnly;
      copy.applyMaybeIncorrectFixes = applyMaybeIncorrectFixes;
      return copy;
    }

    /** Whether changing from {@code this} to {@code other} requires restarting rust-analyzer. */
    boolean requiresRestart(@NotNull Settings other) {
      return enabled != other.enabled
          || diagnosticsOnlyWithJetBrainsRust != other.diagnosticsOnlyWithJetBrainsRust
          || !Objects.equals(serverPath, other.serverPath);
    }

    @Override
    public boolean equals(Object o) {
      if (!(o instanceof Settings other)) {
        return false;
      }
      return enabled == other.enabled
          && diagnosticsOnlyWithJetBrainsRust == other.diagnosticsOnlyWithJetBrainsRust
          && runDylint == other.runDylint
          && checkWhileTyping == other.checkWhileTyping
          && checkDelayMillis == other.checkDelayMillis
          && checkSavedPackageOnly == other.checkSavedPackageOnly
          && applyMaybeIncorrectFixes == other.applyMaybeIncorrectFixes
          && Objects.equals(serverPath, other.serverPath)
          && Objects.equals(dylintArguments, other.dylintArguments);
    }

    @Override
    public int hashCode() {
      return Objects.hash(enabled, serverPath, diagnosticsOnlyWithJetBrainsRust, runDylint, dylintArguments,
          checkWhileTyping, checkDelayMillis, checkSavedPackageOnly, applyMaybeIncorrectFixes);
    }
  }

  private Settings state = new Settings();

  public static @NotNull RustAnalyzerSettings getInstance(@NotNull Project project) {
    return project.getService(RustAnalyzerSettings.class);
  }

  @Override
  public @NotNull Settings getState() {
    return state;
  }

  @Override
  public void loadState(@NotNull Settings state) {
    this.state = state;
  }
}
