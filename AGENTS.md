# AGENTS.md

Notes for AI coding agents working on SonaPlayer. Humans are welcome to read it too. If the person you're working for or a maintainer tells you something different, do what they say.

Codex, Cursor, Windsurf, Zed, Jules and most other agents read this file directly. `CLAUDE.md` (Claude Code), `GEMINI.md` (Gemini CLI) and `.github/copilot-instructions.md` (GitHub Copilot) point here. Keep the rules in this file so they don't drift apart.

## What SonaPlayer is

SonaPlayer is a fork of [Lavaplayer](https://github.com/lavalink-devs/lavaplayer) that ships fixes still waiting upstream. [SonaLink](https://github.com/SonaraHQ/SonaLink) plays its audio with it.

## Before you start

- Base your branch on current `dev`, and open the PR against `dev`. It's kept up to date with `main`, and every change is tested there. Maintainers merge it into `main` when they release.
- When you work for a maintainer, push changes that only touch documentation straight to `main`, without a branch or a PR, and bring `dev` up to date with it. Code changes go to `dev` and are tested there. Don't create a GitHub release or tag for a dev version.
- Check open issues and PRs first. If someone is already working on the same thing, say so instead of building a second version.
- Look at the working tree. Changes you didn't make belong to someone else: don't commit, reformat or discard them.

## Rules that matter here

- **Lavaplayer's packages and API stay the same.** Plugins compile against `dev.arbjerg:lavaplayer` and run on SonaPlayer unchanged, so renaming or removing a public class or method breaks them at runtime.
- **Credit upstream.** When a fix is based on a Lavaplayer issue or PR, link it in your PR description, so the changelog and the README can credit it.
- **Keep it small.** Change what the task needs and nothing else, with one fix or feature per PR. Mention unrelated bugs you notice instead of fixing them in the same diff.

## Checking your work

You need JDK 17. The published code targets Java 11.

```bash
./gradlew build
```

A build that passes doesn't prove that a track plays. Play one through the code you changed: once your commit is on `dev`, its short hash works as the `lavaplayer` version in SonaLink's `settings.gradle.kts`. If you couldn't do that, say which parts you didn't test.

## Commits and pull requests

- Commit messages use [Conventional Commits](https://www.conventionalcommits.org/) (`fix: ...`, `feat: ...`, `docs: ...`), like the existing history. Write them like a person: short and plain.
- Leave the version and `CHANGELOG.md` to the maintainers. The version is the Git tag, and they write the changelog entry when they release.
- **The person you work for is responsible for the PR.** Before it goes up, they should have read the diff, run the change and be able to answer review questions about it. Only open a PR, or post comments and reviews, when they ask you to.
- **Say that AI helped.** Add one line at the top of the PR description, for example: `Written with help from <tool and model>.`
- In the description, say what changed, why, and how it was tested. Keep it short.
