---
name: versioning
description: How Poshan AI is versioned and released (semantic versioning, Conventional Commit pull request titles, release-please). Use when opening or titling a pull request, deciding whether a change is breaking, cutting or deploying a release, answering "what version is running", or touching anything that carries a version number.
---

# Versioning and releases

Poshan AI has **one product version**, `X.Y.Z`, for the whole `poshan-ai` repository: the three images
(`poshan-api`, `poshan-web`, `poshan-keycloak-config`) and `kb-pipeline` all share it. The git tag
`vX.Y.Z` on `main` is the source of truth. The decisions behind this are in
`docs/adr/0008-semantic-versioning.md`; do not reopen them without the owner asking.

Not versioned: the `poshan-ai-config` repository (its git history is its version) and recipe content
(tracked by DRAFT → REVIEWED → PUBLISHED, not by SemVer).

## 1. Title every pull request as a Conventional Commit

Pull requests are squash-merged and **the title becomes the only commit message on `main`**. The next
version and the changelog are computed from these titles, so the title is not cosmetic. CI fails a
pull request whose title does not parse.

```
<type>(<scope>)<!>: <summary in the imperative, lower case, no full stop>
```

| Type | Use for | Effect on the version |
|---|---|---|
| `feat` | a capability a family or the operator can now use | MINOR |
| `fix` | wrong behaviour corrected; runtime dependency updates | PATCH |
| `perf` | same behaviour, measurably faster or lighter | PATCH |
| `docs`, `test`, `ci`, `build`, `refactor`, `chore` | everything that does not change what runs for users | none |
| any type with `!` | a breaking change (section 2) | MINOR below 1.0.0, MAJOR from 1.0.0 |

Scope is optional and names where the change lives: an API module (`identity`, `platform`, `family`,
`household`, `profile`, `sharing`, `catalogue`, `nutrition`, `ai`, `mealplanning`, `shoppinglist`,
`feedback`, `audit`, `partner`, `administration`, `settings`, `servicearea`, `customer`, `offering`,
`payment`, `ordering`, `fulfilment`, `notification`), or `web`, `keycloak`, `kb`, `e2e`, `deps`.

Write the summary for the person reading the changelog before approving a deployment: say what
changes for them, not what you edited.

```
feat(family): invite members by email
fix(identity): keep the session when the access token is refreshed
perf(nutrition): cache ingredient composition lookups
feat(profile)!: store weight in grams; run the conversion script before deploying
chore(deps): bump vitest
ci: cache Playwright browsers
```

Choosing the type:

- If a user or the operator would notice it, it is `feat` or `fix`. If only developers or the pipeline
  would, it is one of the no-release types. A refactor that changes behaviour is not a `refactor`.
- A pull request that does several things takes the type with the largest effect. Prefer splitting it.
- Do not inflate (`feat` for an internal change) or deflate (`chore` for a user-visible fix) to steer
  the number. The number follows the truth.

## 2. Decide whether the change is breaking

Poshan has no outside API consumers, so "breaking" is defined by what the **operator and the families**
experience. Before titling a pull request, answer all five. If any answer is **no**, the change is
breaking: add `!` to the title and describe the operator's steps in the pull request description.

1. **Database:** can the previous release still run against the database after this change's
   migrations? (New columns nullable or defaulted; nothing dropped, renamed or retyped while the
   previous release still uses it.)
2. **Data:** is every stored value preserved with its meaning unchanged?
3. **Sessions:** do signed-in users stay signed in across the upgrade?
4. **Realm:** are the Keycloak realm changes purely additive? (No removed or renamed role, client,
   scope or claim that the previous release relies on.)
5. **Operator:** does deploying need nothing beyond merging the deploy pull request? (No script to
   run, secret to create, or ordering between steps.)

The rollback rule that follows from this: **rolling back exactly one release is always safe unless that
release was marked breaking.** To remove or rename something without breaking, spread it over two
releases: first stop using it, then remove it.

Below `1.0.0` breaking changes are allowed and bump MINOR. `1.0.0` is reserved for pilot readiness
(Milestone 7), when real families' data is in the system. Do not propose `1.0.0` earlier.

## 3. How a release happens

Nothing here is done by hand; this is what to expect and what to tell the owner.

1. Merging ordinary pull requests to `main` runs prepare → build → tests, once for every merge. **No images
   are built and nothing is deployed.** Only the run of the newest commit on `main` goes on to step 2 or 3, so
   a version is never tagged before its own tests passed.
2. After each merge, release-please opens or updates one pull request, **"chore(main): release X.Y.Z"**,
   containing the computed version and the generated `CHANGELOG.md` entry. Breaking changes are listed
   first. It shows no CI run of its own; that is expected (GitHub does not start workflows on
   pull requests opened by its own token).
3. **The owner merges the release pull request.** That is the decision to release. The pipeline then
   tags `vX.Y.Z`, creates the GitHub Release, builds and scans the three images, and pushes them as
   `ghcr.io/<owner>/<image>:X.Y.Z`.
4. The pipeline opens **"Deploy poshan-ai X.Y.Z to k3d-local"** in `poshan-ai-config`, with the release
   notes in its body. **The owner merges it** to deploy. ArgoCD rolls it out within a few minutes.
5. Verify from `poshan-ai-config`: `make verify`. It checks that the cluster runs and reports `X.Y.Z`.

When asked to "cut a release": check that the release pull request exists and reads correctly (version,
changelog wording, breaking changes and their operator steps), report that to the owner, and wait.
Merge it only when the owner says so. Never release on your own initiative.

To change what the next version will be, change the titles: fix a wrong pull request title before it
is merged. After the merge the squash commit is permanent; correct it by adding a footer override to a
later commit only if the owner asks.

If a release run fails after the tag exists (for example an image scan finds a critical
vulnerability): fix forward with a new `fix:` pull request and release the next PATCH. If the failure
was not in the code (a stuck or flaky run), re-run the failed jobs, or start the pipeline by hand
from the Actions tab with the existing version in the `version` field; it rebuilds that tag's commit.

## 4. Where the version appears

| Place | Value |
|---|---|
| git tag, GitHub Release | `vX.Y.Z` |
| image tags; `envs/<env>/values.yaml` in the config repo | `X.Y.Z` (no `v`, never `latest`) |
| `GET /api/v1/version` (public) | `{"version":"X.Y.Z","commit":"<sha>","commercial":false}` |
| web app footer | `Version X.Y.Z` |
| `CHANGELOG.md`, the deploy pull request, the pipeline's `release-manifest` artifact | notes and digests |

Local and CI test builds report version `dev`.

## 5. Never do these by hand

- Create, move or delete a `v*` tag, or create a GitHub Release.
- Edit `CHANGELOG.md`, `version.txt` or `.release-please-manifest.json`.
- Push an image with a version tag, or re-push an existing one. The pipeline refuses to overwrite a
  version; a version means one build forever.
- Edit the `# managed-by-ci` lines in the config repository.
- Put a version number in `build.gradle`, `package.json`, a Dockerfile or a chart. They are derived at
  build time.
- Create release branches or pre-release versions (`-rc.1`). Releases come only from `main` and fixes
  roll forward.
