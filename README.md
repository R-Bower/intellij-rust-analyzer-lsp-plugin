# <img src="./src/main/resources/META-INF/pluginIcon.svg" width="32" /> rust-analyzer LSP IntelliJ Plugin

[![GitHub License](https://img.shields.io/github/license/ChrisCarini/rust-analyzer-lsp-intellij-plugin?style=flat-square)](https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/blob/master/LICENSE)
[![All Contributors](https://img.shields.io/github/all-contributors/ChrisCarini/rust-analyzer-lsp-intellij-plugin?color=ee8449&style=flat-square)](#contributors)
[![GitHub Workflow Status](https://img.shields.io/github/actions/workflow/status/ChrisCarini/rust-analyzer-lsp-intellij-plugin/build.yml?branch=main&logo=GitHub&style=flat-square)](https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/actions/workflows/build.yml)
[![GitHub Workflow Status](https://img.shields.io/github/actions/workflow/status/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compatibility.yml?branch=main&label=IntelliJ%20Plugin%20Compatibility&logo=GitHub&style=flat-square)](https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/actions/workflows/compatibility.yml)

<!-- Plugin description -->
A plugin for JetBrains IntelliJ IDE providing a `rust-analyzer` LSP. This plugin is currently a PoC-only, and was initially created to explore IntelliJ's LSP support. It is not intended for production use. Feel free to open a GitHub issue if you'd like to see this plugin developed further.
<!-- Plugin description end -->

This plugin runs [`rust-analyzer`, the implementation of LSP for Rust](https://rust-analyzer.github.io/). It looks for the executable on `PATH`, then in `~/.cargo/bin`, then in `/opt/homebrew/bin`. Install it with `rustup component add rust-analyzer`, or set its path in **Settings | Languages & Frameworks | rust-analyzer**.

Tested in IntelliJ.

## WSL

For a project opened from WSL, such as `\\wsl.localhost\Ubuntu\home\me\project`, rust-analyzer runs inside WSL next to the Rust toolchain, the way it does with VS Code's WSL extension. Install rust-analyzer, `cargo-dylint` and `dylint-link` inside WSL. The plugin looks in `~/.cargo/bin`, `/usr/local/bin` and `/usr/bin` inside WSL. A path set in the settings is a path inside WSL, such as `~/.cargo/bin/rust-analyzer`. Paths in `rust-analyzer.toml` are paths inside WSL too. This needs IntelliJ 2026.3 or later.

## Configuration

Put project-wide rust-analyzer settings in a `rust-analyzer.toml` file at the project root. It takes the same keys as the `rust-analyzer.*` settings in VS Code, without the `rust-analyzer.` prefix. The plugin sends the whole file to rust-analyzer as client settings, the way VS Code sends `settings.json`, so global keys such as `linkedProjects` work too. Saving the file applies the change without restarting rust-analyzer.

```toml
linkedProjects = ["Cargo.toml", "lint-rules/my-lint/Cargo.toml"]

[rustc]
source = "discover"
```

**Settings | Languages & Frameworks | rust-analyzer** holds the per-user settings: the rust-analyzer path, whether to start it at all, and Dylint. Keys in `rust-analyzer.toml` override this page.

## Dylint

Turn on **Run Dylint instead of cargo check** to see [Dylint](https://github.com/trailofbits/dylint) lints in the editor. rust-analyzer then runs `cargo dylint --all -- --all-targets --message-format=json` on save. The **Dylint arguments** field replaces `--all`. `cargo-dylint` and `dylint-link` must be installed.

## Checking while you type

By default, rust-analyzer runs its check, `cargo check` or `cargo dylint`, when you save. Turn on **Check automatically after typing stops, not just on save** to run it once you pause for the **Delay**, 1000 ms by default. The check reads files from disk, so the plugin saves the edited Rust file first, like VS Code's `files.autoSave: afterDelay`. Only one check runs at a time. A new check stops the one still running, and typing again before the delay passes skips the pending save.

## Checking the file you open

rust-analyzer runs its check when you save, and once at startup after it has primed its caches, which can take a while in a large workspace. Selecting a file doesn't start a check, so the plugin starts one when you select a Rust file that no check has covered since the last change. If rust-analyzer is still loading the workspace, or a check is running, it waits for that to finish first. With the whole workspace checked, one check covers every file. With only the saved file's package checked, each package is checked the first time you select one of its files.

## Checking only the package you edit

By default, rust-analyzer checks the whole Cargo workspace after a save. Turn on **Check only the package of the saved file, not the whole workspace** to check just the package that contains the file, plus the workspace packages it depends on. This helps most when other packages depend on the one you edit, because they aren't checked again. For a package nothing else depends on, it changes little.

The plugin sets `check.workspace = false`. With Dylint it also passes `--package {label}`, which rust-analyzer replaces with the saved file's package. rust-analyzer then skips its workspace-wide check at startup. A package's first check can take longer than later ones, because Cargo builds its dependencies again with that package's features. If `rust-analyzer.toml` sets `check.overrideCommand`, add `{label}` to it yourself.

## Applying all fixes in a file

**Code | Apply Check Fixes in File** applies every machine-applicable suggestion from the last check, such as a Dylint lint's suggested replacement, to the current Rust file. It's one undo step. To give it a shortcut, search for "Apply Check Fixes" in **Settings | Keymap**.

It applies only fixes that rustc marks as machine-applicable. To also apply fixes that rustc marks "maybe incorrect", turn on **Also apply fixes marked "maybe incorrect"**. Such a fix can need a manual change afterwards. Either way, it skips fixes that touch other files and fixes that overlap one it already applied. A lint has to come with a suggestion, for example through `span_lint_and_sugg`, for there to be anything to apply. The fixes come from the last check. If the file has changed since then, the action saves it, runs the check and applies the fixes when the check finishes. Nothing is applied if you edit the file before that.

Applying fixes saves the file, so rust-analyzer runs the check again and its warnings match the fixed code. This applies to this action and to single quick fixes from the light bulb.

## Dylint libraries

To work on a Dylint library itself, set `rustc.source = "discover"` as in the example above, and add the following to the library's `Cargo.toml`:

```toml
[package.metadata.rust-analyzer]
rustc_private = true
```

## Using it with the JetBrains Rust plugin

The plugin runs alongside the JetBrains Rust plugin. While that plugin is enabled, rust-analyzer only provides diagnostics and their quick fixes. Completion, navigation and highlighting stay with the JetBrains Rust plugin. Clear **Only use rust-analyzer for diagnostics while the JetBrains Rust plugin is enabled** to turn on every rust-analyzer feature. If the JetBrains Rust plugin's external linter is also on, compiler errors can show up twice.

## Contributors

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/ChrisCarini"><img src="https://avatars.githubusercontent.com/u/6374067?v=4?s=100" width="100px;" alt="Chris Carini"/><br /><sub><b>Chris Carini</b></sub></a><br /><a href="#bug-ChrisCarini" title="Bug reports">🐛</a> <a href="#code-ChrisCarini" title="Code">💻</a> <a href="#doc-ChrisCarini" title="Documentation">📖</a> <a href="#example-ChrisCarini" title="Examples">💡</a> <a href="#ideas-ChrisCarini" title="Ideas, Planning, & Feedback">🤔</a> <a href="#maintenance-ChrisCarini" title="Maintenance">🚧</a> <a href="#question-ChrisCarini" title="Answering Questions">💬</a> <a href="#review-ChrisCarini" title="Reviewed Pull Requests">👀</a></td>
    </tr>
  </tbody>
</table>

<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->

<!-- ALL-CONTRIBUTORS-LIST:END -->