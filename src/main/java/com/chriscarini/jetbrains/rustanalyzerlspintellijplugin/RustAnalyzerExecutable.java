package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.PathEnvironmentVariableUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.platform.eel.EelDescriptor;
import com.intellij.platform.eel.path.EelPath;
import com.intellij.platform.eel.path.EelPathException;
import com.intellij.platform.eel.provider.EelPathConversionsKt;
import com.intellij.platform.eel.provider.EelProviderUtil;
import com.intellij.platform.eel.provider.LocalEelDescriptor;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/**
 * Finds the rust-analyzer executable in the environment the project lives in: the local machine, WSL or a container.
 *
 * <p>For a project inside WSL, the IDE runs on Windows but rust-analyzer has to run inside WSL, next to the code and the
 * Rust toolchain. The LSP client starts the server inside the project's environment by itself, and converts file paths
 * in both directions. This class only has to return a path that is valid inside that environment.
 */
final class RustAnalyzerExecutable {

  static final String SETTINGS_PATH = "Settings | Languages & Frameworks | rust-analyzer";

  private static final String NAME = "rust-analyzer";

  private RustAnalyzerExecutable() {
  }

  /**
   * Returns the path to start rust-analyzer with. For a project inside WSL or a container, this is a path inside that
   * environment, such as {@code /home/me/.cargo/bin/rust-analyzer}.
   */
  static @NotNull String find(@NotNull Project project) throws ExecutionException {
    String configured = StringUtil.notNullize(RustAnalyzerSettings.getInstance(project).getState().serverPath).trim();
    EelDescriptor environment = EelProviderUtil.getEelDescriptor(project);
    return environment instanceof LocalEelDescriptor
        ? findLocally(configured)
        : findInEnvironment(configured, environment);
  }

  private static @NotNull String findLocally(@NotNull String configured) throws ExecutionException {
    String home = System.getProperty("user.home");
    if (!configured.isEmpty()) {
      Path path = Path.of(expandHome(configured, home));
      if (!Files.isExecutable(path)) {
        throw notFoundAt(path.toString());
      }
      return path.toString();
    }

    String executable = SystemInfo.isWindows ? NAME + ".exe" : NAME;
    Path onPath = PathEnvironmentVariableUtil.findFirst(executable);
    if (onPath != null) {
      return onPath.toString();
    }

    List<Path> candidates = List.of(
        Path.of(home, ".cargo", "bin", executable),
        Path.of("/opt/homebrew/bin", NAME));
    for (Path candidate : candidates) {
      if (Files.isExecutable(candidate)) {
        return candidate.toString();
      }
    }

    throw new ExecutionException(NAME + " was not found on PATH or in ~/.cargo/bin. Install it with "
        + "`rustup component add rust-analyzer`, or set its path in " + SETTINGS_PATH + ".");
  }

  private static @NotNull String findInEnvironment(@NotNull String configured, @NotNull EelDescriptor environment)
      throws ExecutionException {
    String home = EelProviderUtil.toEelApiBlocking(environment).getUserInfo().getHome().toString();

    if (!configured.isEmpty()) {
      EelPath path = toEnvironmentPath(configured, home, environment);
      if (path == null || !exists(path)) {
        throw notFoundAt(configured);
      }
      return path.toString();
    }

    List<String> candidates = List.of(
        home + "/.cargo/bin/" + NAME,
        "/usr/local/bin/" + NAME,
        "/usr/bin/" + NAME,
        "/home/linuxbrew/.linuxbrew/bin/" + NAME);
    for (String candidate : candidates) {
      EelPath path = parse(candidate, environment);
      if (path != null && exists(path)) {
        return path.toString();
      }
    }

    throw new ExecutionException(NAME + " was not found in ~/.cargo/bin, /usr/local/bin or /usr/bin in "
        + environment.getName() + ". Install it there with `rustup component add rust-analyzer`, "
        + "or set its path in " + SETTINGS_PATH + ".");
  }

  /**
   * Accepts a path inside the environment, such as {@code ~/.cargo/bin/rust-analyzer}, or a path to the same file as the
   * IDE sees it, such as {@code \\wsl.localhost\Ubuntu\home\me\.cargo\bin\rust-analyzer} from the file chooser.
   */
  private static @Nullable EelPath toEnvironmentPath(@NotNull String configured, @NotNull String home,
      @NotNull EelDescriptor environment) {
    EelPath parsed = parse(expandHome(configured, home), environment);
    if (parsed != null) {
      return parsed;
    }
    try {
      Path hostPath = Path.of(configured);
      if (environment.equals(EelProviderUtil.getEelDescriptor(hostPath))) {
        return EelPathConversionsKt.asEelPath(hostPath);
      }
    } catch (InvalidPathException | EelPathException ignored) {
      // Not a path to a file in this environment.
    }
    return null;
  }

  /** Replaces a leading {@code ~} with {@code home}. */
  private static @NotNull String expandHome(@NotNull String path, @NotNull String home) {
    return path.equals("~") || path.startsWith("~/") ? home + path.substring(1) : path;
  }

  private static @Nullable EelPath parse(@NotNull String path, @NotNull EelDescriptor environment) {
    try {
      return EelPath.parse(path, environment);
    } catch (EelPathException e) {
      return null;
    }
  }

  private static boolean exists(@NotNull EelPath path) {
    try {
      return Files.isRegularFile(EelPathConversionsKt.asNioPath(path));
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static @NotNull ExecutionException notFoundAt(@NotNull String path) {
    return new ExecutionException(NAME + " was not found at " + path + ". Check " + SETTINGS_PATH + ".");
  }
}
