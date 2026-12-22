# Copilot instructions

The full instructions for coding agents are in [AGENTS.md](../AGENTS.md) at the repository root. Read it before you change anything. The rules that matter most:

- Base your branch on `dev` and open the PR against `dev`: every change is tested there before a release.
- Lavaplayer's packages and public API stay the same: plugins compiled against Lavaplayer run on it unchanged.
- Build with JDK 17: `./gradlew build`. Then play a track through the code you changed.
- Commits use Conventional Commits (`fix: ...`, `feat: ...`). Leave the version and `CHANGELOG.md` to the maintainers.
- Change only what the task needs. A person reviews and runs the change before a PR goes up, and the PR description says that AI helped.
