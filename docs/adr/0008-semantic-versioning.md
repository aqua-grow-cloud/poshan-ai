# 0008: Semantic versioning and releases

Status: accepted (2026-11-12)

## Context

Through Milestone 1 every merge to `main` built images tagged with the commit SHA and requested a
deployment. A SHA says nothing about what changed or whether an upgrade is safe, and a deploy
approval read "three SHAs changed". Before business features and real families arrive, releases need
names that carry meaning.

## Decision

- **One product version** `X.Y.Z` for the `poshan-ai` repository, shared by the three images and
  `kb-pipeline`. The git tag `vX.Y.Z` on `main` is the source of truth; image tags, the API's reported
  version and the web footer are derived from it at build time. `poshan-ai-config` and recipe content
  are not versioned.
- **Meaning.** MINOR: a new capability for families or the operator. PATCH: a fix, a performance
  improvement, or a runtime dependency update. Breaking: the operator or families feel the upgrade
  (a manual step, reshaped or lost data, a forced re-login, a non-additive realm change, or a release
  that cannot be rolled back by one version).
- **Below 1.0.0** until pilot readiness (Milestone 7). Milestone 1 is `0.1.0`. Breaking changes bump
  MINOR below 1.0.0 and MAJOR afterwards.
- **Computed, not chosen.** Pull requests are squash-merged; the title is a Conventional Commit and is
  checked by CI. release-please computes the next version and writes `CHANGELOG.md`.
- **Releases are deliberate.** Ordinary merges run prepare, build and tests only. release-please keeps
  one open release pull request; merging it tags the version, creates the GitHub Release, builds and
  scans the images (`<image>:X.Y.Z`, never overwritten, no `latest`) and opens the deploy pull request
  in `poshan-ai-config` with the release notes. Releasing and deploying are two separate approvals.
- **Rollback rule.** Every release must run against the database as the next release leaves it, so
  rolling back one release is safe unless that release was marked breaking.
- **One line of development.** Releases only from `main`; no maintenance branches and no pre-release
  versions; fixes roll forward as a new PATCH.
- **Authoring rule.** The author of each pull request runs the breaking-change checklist in
  `.claude/skills/versioning/SKILL.md`; the owner sees breaking changes at the top of the release
  pull request.

## Consequences

- A deploy approval now reads "0.3.0: these changes" instead of commit hashes.
- Release and deploy pull requests are opened by GitHub's own token, so they show no CI run of their
  own. Accepted in preference to storing a personal access token.
- Images are built only at release time, so an image-scan failure appears after the tag exists. The
  remedy is a new PATCH release; a version is never rebuilt from different code.
- A `feat(kb):` change can cut a release whose images are functionally unchanged. Accepted to keep one
  version per repository.
- The public endpoint is `GET /api/v1/version`, not `/actuator/info`: the ingress exposes only `/api`,
  `/oauth2`, `/login` and `/logout`, and opening the actuator path to the outside for one value would
  widen the attack surface.
- The changelog starts at `0.1.0`. History before the convention is summarised by hand in
  `CHANGELOG.md`.

Supersedes the "tagged with the commit" part of ADR 0004; the GitOps flow itself is unchanged.
