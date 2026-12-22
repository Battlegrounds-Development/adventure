# adventure (BGSAdventure)

Paper 1.21.8 plugin for the Battlegrounds server: timed **rotation tracks** of adventure worlds (`/adventure` menu, rotation broadcasts, a shrinking world border), **extraction zones** players stand in to get out, a **penalty** (wither + blindness) for anyone still in a closed map, **weather** (blizzards), an **item limiter** per world, `/chance`, and PlaceholderAPI placeholders (`%adventurebgs_...%`). Depends on BGSCore (core-api), Multiverse-Core, BetterRTP, PlaceholderAPI; Oraxen optional.

Build and test (Java 21, GitHub Packages token needed for core-api):
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token)
./gradlew build
```
Tests are JUnit 5 + MockBukkit under `src/test/java`. Most managers take core-api services in the constructor, so tests pass fakes (e.g. a manual-clock `TaskService`).

Knowledge files:
- `.claude/knowledge/architecture.md`: classes, core-api services, config, threading, lifecycle
- `.claude/knowledge/decisions.md`: owner decisions and confirmed behaviours (rules)
- `.claude/knowledge/gotchas.md`: pitfalls with file:line
- `.claude/knowledge/conventions.md`: org-wide build, release, PR and server rules
