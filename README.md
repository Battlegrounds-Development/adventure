# BGSAdventure

[![CI](https://github.com/Battlegrounds-Development/adventure/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Battlegrounds-Development/adventure/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/Battlegrounds-Development/adventure?sort=semver&display_name=tag)](https://github.com/Battlegrounds-Development/adventure/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Battlegrounds-Development/adventure/total)](https://github.com/Battlegrounds-Development/adventure/releases)
![Paper](https://img.shields.io/badge/Paper-1.21.8-blue)
![Java](https://img.shields.io/badge/Java-21-orange)

Rotating adventure worlds for the Battlegrounds server: timed world rotations per track with a GUI, extraction zones, world borders, weather effects, death/logout penalties and an entry item limiter.

## Download

**[⬇ Download the latest release](https://github.com/Battlegrounds-Development/adventure/releases/latest)**: grab `BGSAdventure-<version>.jar` from the release's Assets.

- Release candidates (`-rc.N`) are listed on the [Releases page](https://github.com/Battlegrounds-Development/adventure/releases) as pre-releases.
- Every pull request's CI run also attaches a test jar; the link is in the PR's "BGS CI" comment.
- Release jars carry [build provenance](https://github.com/Battlegrounds-Development/adventure/attestations). Verify with `gh attestation verify <jar> -R Battlegrounds-Development/adventure`.

## Requirements

| | Version |
|---|---|
| Server | Paper 1.21.8 |
| Java | 21 |
| [BGSCore](https://github.com/Battlegrounds-Development/core/releases/latest) | 1.0.0+ |
| Multiverse-Core | required |
| BetterRTP | required |
| PlaceholderAPI | required (2.12.x) |
| Oraxen | optional (item names via BGSCore's Oraxen service) |

## Installation

1. Install the plugins listed under Requirements.
2. Drop `BGSAdventure-<version>.jar` into `plugins/` and restart the server.
3. Edit `plugins/BGSAdventure/config.yml`: define rotation tracks under `rotation` (cycle length, start time, GUI slots and the worlds in each track), then tune `broadcast`, `penalty`, `world-border`, `item-limiter`, `extraction` and `weather`. Apply changes with `/adventure reload`.

PlaceholderAPI placeholders (`%adventurebgs_<key>[_<track>]%`): `minutes_left`, `time_left`, `current_world_chat`, `next_world_chat`. Without a track suffix the player's current world decides the track.

## Commands & permissions

| Command | Permission | Description |
|---|---|---|
| `/adventure` | — | Open the adventure menu / teleport to the current adventure world |
| `/adventure reload` | `adventure.admin` (default: op) | Reload `config.yml` |
| `/adventure tp <track> <player>` | `adventure.admin` (default: op) | Send a player into a track's current world (respects the entry window and item limiter) |
| `/chance <weight%"command",...>` | `adventure.chance` (default: op) | Run one of several commands, picked by weight |

## Building from source

```bash
export GITHUB_TOKEN=$(gh auth token)   # GitHub Packages needs a token with read:packages, even for public packages
./gradlew build                        # jar in build/libs/
```

The build uses the shared [BGS Gradle conventions](https://github.com/Battlegrounds-Development/build-logic/blob/main/docs/gradle-conventions.md).

## Releasing

Versions come only from git tags (SemVer). On `main`:

```bash
git tag v1.3.0 && git push origin v1.3.0        # or v1.3.0-rc.1 for a release candidate
```

CI builds, tests, attaches the jar to a GitHub Release, and attests its provenance.
