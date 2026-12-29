# Repository Guidelines

## Project Structure

VibeWallet is a newly initialized Git repository. The first implementation should document its stack and directory layout in `README.md`. Identify the application entry point and the locations of source code, tests, and any assets. Follow the chosen framework's directory conventions and update the README when entry points or paths change.

## Build, Test, and Development Commands

The repository currently has no build, test, or local development commands. When the first implementation lands, document the prerequisites, dependency installation, local startup, build, and test commands in `README.md`. Include any required local configuration and verify the commands from a fresh checkout.

## Coding Style and Naming

Write clean, readable, self-explanatory code. Use full, clear names for variables, fields, parameters, methods, classes, and DTOs without obscure abbreviations, following `GLOSSARY.md` and the language's standard conventions (ktlint for Kotlin, ESLint/Prettier for TypeScript). Apply SOLID principles and modern patterns (state machines, ports and adapters, immutable DTOs/value objects). Keep the modular monolith scalable and loosely coupled (low coupling, unidirectional module dependencies enforced via Spring Modulith). Name directories clearly and meaningfully, and keep only the files required for each directory's responsibility.

## Testing

The repository has no test runner or coverage target yet. When adding tests, use the framework's naming and discovery conventions, and document how to run the full suite and a single test file. Cover the behavior changed by the contribution and report any manual verification when automated checks are unavailable.

## Commits and Pull Requests

Use clear, complete, human-readable commit messages and Pull Request descriptions (context, ticket reference, summary of changes, and verification results). All pushes and integrations must go through Pull Requests into `dev` or other working branches, **never into `main`** — pushing or opening Pull Requests into `main` is forbidden. Only `Morgenmufel` and `DanilRadkovich` may merge Pull Requests into `dev`.

For parallel subagent work on the same machine, always use `git worktree` (an isolated working tree and dedicated branch per parallel task/subagent). Include screenshots for visible changes once the project has a UI.

## Agent skills

### Issue tracker

Issues and specs live under `.scratch/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Use a single-context layout with a root glossary and `docs/adr/`. See `docs/agents/domain.md`.
