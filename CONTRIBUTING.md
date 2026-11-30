# Contributing to MESA-Android

## Getting set up

```bash
git clone https://github.com/jkjamies/MESA-Android.git
cd MESA-Android
git config core.hooksPath .githooks    # keeps the agent instruction mirrors in sync
```

Requires JDK 17+ and the Android SDK (for Android targets and instrumented tests).

## Verifying a change

| What | Command |
|:---|:---|
| Full build, JVM/KMP unit tests, and Android Lint | `./gradlew build` |
| Formatting, license headers, and static analysis | `./gradlew spotlessCheck detekt` |
| Auto-format Kotlin and `.gradle.kts` files | `./gradlew spotlessApply` |
| Published API / ABI compatibility check | `./gradlew checkKotlinAbi` |
| Update recorded ABI dumps after intentional API change | `./gradlew updateKotlinAbi` |
| Multi-module API documentation (Dokka HTML) | `./gradlew :dokkaGeneratePublicationHtml` |
| Android instrumented tests (requires emulator/device) | `./gradlew connectedAndroidTest` |
| Strata JVM tests | `./gradlew :strata:jvmTest` |
| Trapeze JVM tests | `./gradlew :trapeze:jvmTest` |
| Agent docs in sync | `scripts/sync-agent-docs.sh --check` |

CI runs `./gradlew spotlessCheck detekt`, `./gradlew build`, `./gradlew checkKotlinAbi`,
`scripts/sync-agent-docs.sh --check`, and `./gradlew connectedAndroidTest` on API 28 and
API 34 emulators.

## Architecture rules

[`AGENTS.md`](AGENTS.md) is the full guide and the source of truth. In short:

- **Three independent libraries:** `trapeze` (core UDF), `trapeze-navigation` (navigation layer),
  and `strata` (actor/framework-agnostic business logic), plus `trapeze-test` and `mesa-bom`.
  The `app/` and `features/` modules are an unpublished sample app.
- **Strict UDF:** `UI → Event → eventSink → StateHolder → State → UI`. UI composables are
  stateless (`@Composable (Modifier, State) -> Unit`). Logic lives in `TrapezeStateHolder`, never
  in Android ViewModels.
- **Module boundaries (sample features):** `api/` has no internal dependencies; `domain/` depends
  on `api/`; `data/` depends on `domain/`; `presentation/` depends on `api/` only.
- **Explicit API & ABI stability:** All four published libraries run with `explicitApi()` and
  binary compatibility validation (`{module}/api/`). Any public API change must be intentional and
  accompanied by updated ABI dumps via `./gradlew updateKotlinAbi`.
- **Safe messages:** Always pass explicit user-facing copy to `TrapezeMessage(message, cause)`.
  Never pipe `throwable.message` to the UI.
- **UiFactory function references:** Return `::FooUi` from `Trapeze.UiFactory.create`, never a
  composable lambda (see [`AGENTS.md`](AGENTS.md)).

## Instruction files

`AGENTS.md` is canonical. `CLAUDE.md`, `GEMINI.md`, `.junie/guidelines.md`, and
`.github/copilot-instructions.md` are byte-identical copies. Edit `AGENTS.md`, then:

```bash
scripts/sync-agent-docs.sh
```

CI fails if they diverge; the pre-commit hook catches it first.

## Skills

Repository skills live in `.claude/skills/` and encode these conventions into scaffolding and
review checklists. **When you change a public API or build convention, update the affected skills
in the same PR.** A stale skill writes outdated patterns into new files.

## Pull requests

- One logical change per PR. Breaking changes need a `CHANGELOG.md` entry.
- New source and build files must include the Apache 2.0 license header (`2026`, or
  `2026-<currentYear>`).
- New behaviour needs tests: Kotest `BehaviorSpec` in JVM unit tests (`trapeze-test` for
  StateHolders), and JUnit4 + Compose test rule in instrumented tests for Compose runtime and UI
  behaviour.
- Bump module versions only when preparing a release — see the `bump-version` skill.
