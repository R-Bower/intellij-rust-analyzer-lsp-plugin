<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# IntelliJ Platform Plugin Template Changelog

## [Unreleased]

### Added

- Settings page at Settings | Languages & Frameworks | rust-analyzer, with the rust-analyzer path and an option to run Dylint on save
- Read the project's root `rust-analyzer.toml` and send it to rust-analyzer as client settings, reloading it on change
- Run alongside the JetBrains Rust plugin, using rust-analyzer only for diagnostics by default
- Run rust-analyzer inside WSL for projects opened from WSL
- Option to run the check automatically after typing stops, not just on save
- Code | Apply Check Fixes in File, which applies every machine-applicable fix from the last check, such as Dylint suggestions, with an option to also apply fixes marked "maybe incorrect"
- Option to check only the package of the saved file, not the whole workspace
- Applying a quick fix or Apply Check Fixes in File saves the file, which runs the check again
- Selecting a Rust file runs the check for it when no check has covered it since the last change
- Apply Check Fixes in File checks a file that changed since the last check, then applies its fixes

### Changed

- Find rust-analyzer on `PATH`, then in `~/.cargo/bin`, then in `/opt/homebrew/bin`

### Deprecated

### Removed

- The plugin replacement for the JetBrains Rust plugin, so installing this plugin no longer disables it

### Fixed

### Security

## [1.2.3] - 2026-12-19

### Changed

- Upgrading IntelliJ from 2026.3.1 to 2026.3.2

## [1.2.2] - 2026-12-07

### Changed

- Upgrading IntelliJ from 2026.3.0.1 to 2026.3.1

## [1.2.1] - 2026-12-06

### Changed

- Upgrading IntelliJ from 2026.3 to 2026.3.0.1

## [1.2.0] - 2026-11-08

### Changed

- Upgrading IntelliJ from 2026.2.4 to 2026.3

## [1.1.5] - 2026-10-30

### Changed

- Upgrading IntelliJ from 2026.2.3 to 2026.2.4

## [1.1.4] - 2026-09-18

### Changed

- Upgrading IntelliJ from 2026.2.2 to 2026.2.3

## [1.1.3] - 2026-09-03

### Changed

- Upgrading IntelliJ from 2026.2.1 to 2026.2.2

## [1.1.2] - 2026-08-11

### Changed

- Upgrading IntelliJ from 2026.2.0.1 to 2026.2.1

## [1.1.1] - 2026-08-06

### Changed

- Upgrading IntelliJ from 2026.2 to 2026.2.0.1

## [1.1.0] - 2026-07-17

### Changed

- Upgrading IntelliJ from 2026.1.4 to 2026.2

## [1.0.4] - 2026-07-04

### Changed

- Upgrading IntelliJ from 2026.1.3 to 2026.1.4

## [1.0.3] - 2026-06-06

### Changed

- Upgrading IntelliJ from 2026.1.2 to 2026.1.3

## [1.0.2] - 2026-05-16

### Changed

- Upgrading IntelliJ from 2026.1.1 to 2026.1.2

## [1.0.1] - 2026-04-24

### Changed

- Upgrading IntelliJ from 2026.1 to 2026.1.1

## [1.0.0] - 2026-03-26

### Changed

- Upgrading IntelliJ from 2025.3.4 to 2026.1

## [0.2.5] - 2026-03-20

### Changed

- Upgrading IntelliJ from 2025.3.3 to 2025.3.4

## [0.2.4] - 2026-02-20

### Changed

- Upgrading IntelliJ from 2025.3.2 to 2025.3.3

## [0.2.3] - 2026-01-24

### Changed

- Upgrading IntelliJ from 2025.3.1.1 to 2025.3.2

## [0.2.2] - 2026-01-09

### Changed

- Upgrading IntelliJ from 2025.3.1 to 2025.3.1.1

## [0.2.1] - 2025-12-19

### Changed

- Upgrading IntelliJ from 2025.3 to 2025.3.1

## [0.2.0] - 2025-12-09

### Changed

- Upgrading IntelliJ from 2025.2.5 to 2025.3.0

## [0.1.5] - 2025-11-22

### Changed

- Upgrading IntelliJ from 2025.2.4 to 2025.2.5

## [0.1.4] - 2025-10-28

### Changed

- Upgrading IntelliJ from 2025.2.3 to 2025.2.4

## [0.1.3] - 2025-10-03

### Changed

- Upgrading IntelliJ from 2025.2.2 to 2025.2.3

## [0.1.2] - 2025-09-20

### Changed

- Upgrading IntelliJ from 2025.2.1 to 2025.2.2

## [0.1.1] - 2025-08-30

### Changed

- Upgrading IntelliJ from 2025.2 to 2025.2.1

## [0.1.0] - 2025-08-05

### Changed

- Upgrading IntelliJ from 2025.1.4.1 to 2025.2

## [0.0.2] - 2025-08-05

### Changed

- Upgrading IntelliJ from 2025.1.3 to 2025.1.4.1

## [0.0.1] - 2025-07-06

### Added

- Initial Revision. Laying the foundation.

### Changed

- Upgrading IntelliJ from 2025.1.1 to 2025.1.2
- Upgrading IntelliJ from 2025.1 to 2025.1.1

[Unreleased]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.2.3...HEAD
[1.2.3]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.2.2...v1.2.3
[1.2.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.2.1...v1.2.2
[1.2.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.5...v1.2.0
[1.1.5]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.4...v1.1.5
[1.1.4]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.3...v1.1.4
[1.1.3]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.2...v1.1.3
[1.1.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.0.4...v1.1.0
[1.0.4]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.5...v1.0.0
[0.2.5]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.4...v0.2.5
[0.2.4]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.3...v0.2.4
[0.2.3]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.2...v0.2.3
[0.2.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.1...v0.2.2
[0.2.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.5...v0.2.0
[0.1.5]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.4...v0.1.5
[0.1.4]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.3...v0.1.4
[0.1.3]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.2...v0.1.3
[0.1.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.0.2...v0.1.0
[0.0.2]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/compare/v0.0.1...v0.0.2
[0.0.1]: https://github.com/ChrisCarini/rust-analyzer-lsp-intellij-plugin/commits/v0.0.1
