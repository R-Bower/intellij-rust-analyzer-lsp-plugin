package com.chriscarini.jetbrains.rustanalyzerlspintellijplugin;

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.options.SearchableConfigurable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.JBIntSpinner;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.UIUtil;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/** Settings | Languages &amp; Frameworks | rust-analyzer. */
final class RustAnalyzerConfigurable implements SearchableConfigurable {

  static final String ID = "com.chriscarini.jetbrains.rust-analyzer-lsp-intellij-plugin.settings";

  private final Project project;

  private JBCheckBox enabled;
  private TextFieldWithBrowseButton serverPath;
  private JBCheckBox diagnosticsOnlyWithJetBrainsRust;
  private JBCheckBox runDylint;
  private JBTextField dylintArguments;
  private JBCheckBox checkWhileTyping;
  private JBIntSpinner checkDelayMillis;
  private JBCheckBox checkSavedPackageOnly;
  private JBCheckBox applyMaybeIncorrectFixes;

  RustAnalyzerConfigurable(@NotNull Project project) {
    this.project = project;
  }

  @Override
  public @NotNull String getId() {
    return ID;
  }

  @Override
  public String getDisplayName() {
    return "rust-analyzer";
  }

  @Override
  public @Nullable JComponent createComponent() {
    enabled = new JBCheckBox("Start rust-analyzer for Rust files");

    serverPath = new TextFieldWithBrowseButton();
    serverPath.addBrowseFolderListener(project,
        FileChooserDescriptorFactory.singleFile().withTitle("rust-analyzer Executable"));
    if (serverPath.getTextField() instanceof JBTextField field) {
      field.getEmptyText().setText("Search PATH and ~/.cargo/bin");
    }
    diagnosticsOnlyWithJetBrainsRust =
        new JBCheckBox("Only use rust-analyzer for diagnostics while the JetBrains Rust plugin is enabled");

    runDylint = new JBCheckBox("Run Dylint instead of cargo check");
    dylintArguments = new JBTextField();
    runDylint.addItemListener(e -> dylintArguments.setEnabled(runDylint.isSelected()));

    checkWhileTyping = new JBCheckBox("Check automatically after typing stops, not just on save");
    checkDelayMillis = new JBIntSpinner(1000, RustAnalyzerAutoCheck.MIN_DELAY_MILLIS, 60_000, 100);
    checkWhileTyping.addItemListener(e -> checkDelayMillis.setEnabled(checkWhileTyping.isSelected()));
    checkSavedPackageOnly = new JBCheckBox("Check only the package of the saved file, not the whole workspace");

    applyMaybeIncorrectFixes = new JBCheckBox(RustAnalyzerApplyCheckFixesAction.MAYBE_INCORRECT_SETTING);

    return FormBuilder.createFormBuilder()
        .addComponent(enabled)
        .addLabeledComponent("rust-analyzer path:", serverPath)
        .addComponentToRightColumn(comment("In a WSL project, rust-analyzer runs inside WSL, and this is a path there, "
            + "such as ~/.cargo/bin/rust-analyzer."))
        .addComponent(diagnosticsOnlyWithJetBrainsRust)
        .addSeparator()
        .addComponent(runDylint)
        .addLabeledComponent("Dylint arguments:", dylintArguments)
        .addComponentToRightColumn(
            comment("On save, rust-analyzer runs: cargo dylint [arguments] -- --all-targets --message-format=json"))
        .addComponent(checkWhileTyping)
        .addLabeledComponent("Delay (ms):", checkDelayMillis)
        .addComponentToRightColumn(comment("The check reads files from disk, so the edited Rust file is saved first."))
        .addComponent(checkSavedPackageOnly)
        .addComponentToRightColumn(comment("Faster when other packages depend on the one you edit, because they "
            + "aren't checked again. The open file's package is checked when rust-analyzer starts, and other packages "
            + "when you save one of their files."))
        .addSeparator()
        .addComponent(comment("Code | Apply Check Fixes in File"))
        .addComponent(applyMaybeIncorrectFixes)
        .addComponentToRightColumn(comment("Without this, only fixes that rustc marks machine-applicable are applied. "
            + "Fixes marked \"maybe incorrect\" can need a manual change afterwards."))
        .addSeparator()
        .addComponent(comment("Project-wide settings go in " + RustAnalyzerClientConfig.TOML_FILE_NAME
            + " at the project root. Keys in that file override this page."))
        .addComponentFillVertically(new JPanel(), 0)
        .getPanel();
  }

  private static @NotNull JComponent comment(@NotNull String text) {
    return new JBLabel(text, UIUtil.ComponentStyle.SMALL, UIUtil.FontColor.BRIGHTER);
  }

  @Override
  public boolean isModified() {
    return !fromUi().equals(RustAnalyzerSettings.getInstance(project).getState());
  }

  @Override
  public void apply() {
    RustAnalyzerSettings settings = RustAnalyzerSettings.getInstance(project);
    RustAnalyzerSettings.Settings previous = settings.getState().copy();
    RustAnalyzerSettings.Settings updated = fromUi();
    settings.loadState(updated);

    if (previous.requiresRestart(updated)) {
      RustAnalyzerServers.restart(project);
    } else if (previous.runDylint != updated.runDylint
        || previous.checkSavedPackageOnly != updated.checkSavedPackageOnly
        || !Objects.equals(previous.dylintArguments, updated.dylintArguments)) {
      RustAnalyzerServers.configurationChanged(project);
    }
  }

  @Override
  public void reset() {
    RustAnalyzerSettings.Settings state = RustAnalyzerSettings.getInstance(project).getState();
    enabled.setSelected(state.enabled);
    serverPath.setText(state.serverPath);
    diagnosticsOnlyWithJetBrainsRust.setSelected(state.diagnosticsOnlyWithJetBrainsRust);
    runDylint.setSelected(state.runDylint);
    dylintArguments.setText(state.dylintArguments);
    dylintArguments.setEnabled(state.runDylint);
    checkWhileTyping.setSelected(state.checkWhileTyping);
    checkDelayMillis.setNumber(Math.max(RustAnalyzerAutoCheck.MIN_DELAY_MILLIS, state.checkDelayMillis));
    checkDelayMillis.setEnabled(state.checkWhileTyping);
    checkSavedPackageOnly.setSelected(state.checkSavedPackageOnly);
    applyMaybeIncorrectFixes.setSelected(state.applyMaybeIncorrectFixes);
  }

  @Override
  public void disposeUIResources() {
    enabled = null;
    serverPath = null;
    diagnosticsOnlyWithJetBrainsRust = null;
    runDylint = null;
    dylintArguments = null;
    checkWhileTyping = null;
    checkDelayMillis = null;
    checkSavedPackageOnly = null;
    applyMaybeIncorrectFixes = null;
  }

  private @NotNull RustAnalyzerSettings.Settings fromUi() {
    RustAnalyzerSettings.Settings settings = new RustAnalyzerSettings.Settings();
    settings.enabled = enabled.isSelected();
    settings.serverPath = serverPath.getText().trim();
    settings.diagnosticsOnlyWithJetBrainsRust = diagnosticsOnlyWithJetBrainsRust.isSelected();
    settings.runDylint = runDylint.isSelected();
    settings.dylintArguments = dylintArguments.getText().trim();
    settings.checkWhileTyping = checkWhileTyping.isSelected();
    settings.checkDelayMillis = checkDelayMillis.getNumber();
    settings.checkSavedPackageOnly = checkSavedPackageOnly.isSelected();
    settings.applyMaybeIncorrectFixes = applyMaybeIncorrectFixes.isSelected();
    return settings;
  }
}
