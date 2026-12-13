# Merging and releasing

How a change gets onto `main` and out to the stores. The release steps themselves are in
[ANDROID_RELEASE.md](ANDROID_RELEASE.md) (Play) and [IOS_RELEASE.md](IOS_RELEASE.md) (TestFlight).

## Checks on every pull request

| Check | Workflow | What it runs | Runs when |
|---|---|---|---|
| `build` | `ci.yml` | build, lint, ktlint/detekt, unit and screenshot tests | always |
| `emulator` | `instrumented.yml` | gate over the `instrumented (26/30/35)` emulator matrix | always; the matrix is skipped for docs-only changes (`docs/`, `*.md`, `LICENSE`) |
| `ios` | `ios.yml` | shared tests on the iOS simulator, simulator build, screenshots (our Mac runners) | always reports; the job is skipped unless shared/iOS code or Gradle files changed |
| `changes` | `instrumented.yml`, `ios.yml` | decides whether the heavy job runs (GitHub API file list) | always |

Other checks, such as `content` (content checks in `ci.yml`), also run on every pull request but are not required.

Path filters live in the `changes` jobs, not in `on: paths:` (task 874): a skipped job reports
"skipped", which counts as passed, while a workflow that never starts would leave a required check
waiting forever. Branch protection on `main` requires `build`, `emulator` and `ios`, and the branch must be up
to date with `main` (strict) (task 875).

## Merging

- Squash-merge only; the branch is deleted on merge.
- Auto-merge is enabled on this repo (task 877). Queue a pull request to merge itself once every required
  check has passed:

  ```sh
  gh pr merge <number> --auto --squash
  ```

  This works for Dependabot pull requests too. When `main` moves on, update the branch
  (`gh pr update-branch <number>` or the button); auto-merge stays queued and fires after the new run.
  Cancel with `gh pr merge <number> --disable-auto`.
- Agents on agent07 use `~/.hermes/scripts/land_pr.sh`, which also updates a branch that is behind and
  merges only when everything is green.

## Releasing

Pushing an `ios-v*` tag is a TestFlight release: push such tags only as the release step in
[IOS_RELEASE.md](IOS_RELEASE.md). Android releases follow [ANDROID_RELEASE.md](ANDROID_RELEASE.md).
