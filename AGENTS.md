# Repository Guidelines

## Project Structure

VibeWallet is a newly initialized Git repository. The first implementation should document its stack and directory layout in `README.md`. Identify the application entry point and the locations of source code, tests, and any assets. Follow the chosen framework's directory conventions and update the README when entry points or paths change.

## Build, Test, and Development Commands

The repository currently has no build, test, or local development commands. When the first implementation lands, document the prerequisites, dependency installation, local startup, build, and test commands in `README.md`. Include any required local configuration and verify the commands from a fresh checkout.

## Coding Style and Naming

Use the chosen language's standard indentation and naming conventions until the project adopts a formatter or linter. Once configured, use those tools for changed files and document how to run them. Name modules for the behavior they own and follow established file naming patterns as the codebase grows.

## Testing

The repository has no test runner or coverage target yet. When adding tests, use the framework's naming and discovery conventions, and document how to run the full suite and a single test file. Cover the behavior changed by the contribution and report any manual verification when automated checks are unavailable.

## Commits and Pull Requests

There is no commit history to establish a convention. Use short, imperative subjects such as `Add initial project scaffold`. In pull requests, summarize the change and how you verified it, link related issues when available, and include screenshots for visible changes once the project has a UI.

## Agent skills

### Issue tracker

Issues and specs live under `.scratch/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Use a single-context layout with a root glossary and `docs/adr/`. See `docs/agents/domain.md`.
