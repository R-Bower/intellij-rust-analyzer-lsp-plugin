package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.util.execution.ParametersListUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.tomlj.Toml;
import org.tomlj.TomlParseResult;


/**
 * Builds the configuration sent to rust-analyzer, the equivalent of the {@code rust-analyzer.*} section of VS Code's
 * {@code settings.json}.
 *
 * <p>The plugin settings form the base layer. The project's root {@code rust-analyzer.toml} is layered on top, so a key
 * set in the file wins. rust-analyzer only honors workspace-scoped keys from {@code rust-analyzer.toml} by itself, so
 * sending the file as client configuration also makes global keys such as {@code linkedProjects} work.
 */
final class RustAnalyzerClientConfig {

  static final String SECTION = "rust-analyzer";
  static final String TOML_FILE_NAME = "rust-analyzer.toml";
  static final String NOTIFICATION_GROUP = "rust-analyzer LSP";

  private static final Logger LOG = Logger.getInstance(RustAnalyzerClientConfig.class);

  private RustAnalyzerClientConfig() {
  }

  static @NotNull JsonObject build(@NotNull Project project) {
    JsonObject config = fromSettings(RustAnalyzerSettings.getInstance(project).getState());
    JsonObject fromToml = readRootToml(project);
    if (fromToml != null) {
      deepMerge(config, fromToml);
    }
    return config;
  }

  static @Nullable Path rootTomlPath(@NotNull Project project) {
    String basePath = project.getBasePath();
    return basePath == null ? null : Path.of(basePath, TOML_FILE_NAME);
  }

  /**
   * Whether rust-analyzer checks only the package of a saved file, so it also skips the workspace-wide check it
   * otherwise runs once it has loaded the workspace. Follows {@code check.workspace}, and {@code checkOnSave} when that
   * turns checking off.
   */
  static boolean checksSavedPackageOnly(@NotNull JsonObject config) {
    return checksOnSave(config) && !booleanAt(config, true, "check", "workspace");
  }

  /** Whether rust-analyzer runs its check when a file is saved, which {@code checkOnSave} turns off. */
  static boolean checksOnSave(@NotNull JsonObject config) {
    return booleanAt(config, true, "checkOnSave");
  }

  private static boolean booleanAt(@NotNull JsonObject config, boolean fallback, @NotNull String... path) {
    JsonElement element = config;
    for (String key : path) {
      if (!element.isJsonObject() || !element.getAsJsonObject().has(key)) {
        return fallback;
      }
      element = element.getAsJsonObject().get(key);
    }
    return element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
        ? element.getAsBoolean()
        : fallback;
  }

  private static @NotNull JsonObject fromSettings(@NotNull RustAnalyzerSettings.Settings settings) {
    JsonObject config = new JsonObject();
    JsonObject check = new JsonObject();
    if (settings.checkSavedPackageOnly) {
      // rust-analyzer then runs `cargo check -p <package>` itself. A custom command gets the package through {label}.
      check.addProperty("workspace", false);
    }
    if (settings.runDylint) {
      JsonArray command = new JsonArray();
      command.add("cargo");
      command.add("dylint");
      ParametersListUtil.parse(settings.dylintArguments).forEach(command::add);
      if (settings.checkSavedPackageOnly) {
        // rust-analyzer replaces {label} with the package ID of the saved file, such as path+file:///ws/crates/a#0.1.0.
        command.add("--package");
        command.add("{label}");
      }
      command.add("--");
      command.add("--all-targets");
      command.add("--message-format=json");
      check.add("overrideCommand", command);
    }
    if (check.size() > 0) {
      config.add("check", check);
    }
    return config;
  }

  private static @Nullable JsonObject readRootToml(@NotNull Project project) {
    Path path = rootTomlPath(project);
    if (path == null || !Files.isRegularFile(path)) {
      return null;
    }
    try {
      TomlParseResult result = Toml.parse(path);
      if (result.hasErrors()) {
        String errors = result.errors().stream()
            .map(error -> StringUtil.escapeXmlEntities(error.toString()))
            .collect(Collectors.joining("<br>"));
        notifyError(project, "Ignoring " + TOML_FILE_NAME + " because it could not be parsed:<br>" + errors);
        return null;
      }
      return JsonParser.parseString(result.toJson()).getAsJsonObject();
    } catch (IOException | RuntimeException e) {
      LOG.warn("Failed to read " + path, e);
      notifyError(project, "Ignoring " + TOML_FILE_NAME + ": " + StringUtil.escapeXmlEntities(String.valueOf(e.getMessage())));
      return null;
    }
  }

  /** Copies {@code overlay} into {@code base}. Nested objects are merged, and any other value replaces the base value. */
  private static void deepMerge(@NotNull JsonObject base, @NotNull JsonObject overlay) {
    for (Map.Entry<String, JsonElement> entry : overlay.entrySet()) {
      JsonElement existing = base.get(entry.getKey());
      JsonElement value = entry.getValue();
      if (existing != null && existing.isJsonObject() && value.isJsonObject()) {
        deepMerge(existing.getAsJsonObject(), value.getAsJsonObject());
      } else {
        base.add(entry.getKey(), value);
      }
    }
  }

  private static void notifyError(@NotNull Project project, @NotNull String message) {
    NotificationGroupManager.getInstance()
        .getNotificationGroup(NOTIFICATION_GROUP)
        .createNotification("rust-analyzer", message, NotificationType.WARNING)
        .notify(project);
  }
}
