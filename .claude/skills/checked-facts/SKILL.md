---
name: checked-facts
description: Working method for every task in this repository - act only on facts that have been checked, never on assumptions; when a fact cannot be checked cheaply or the answer is a decision, grill the user instead of guessing. Use before stating how code, a library, a tool, the cluster or CI behaves, before choosing between designs, before reporting that something is done, merged, deployed or passing, and whenever you notice yourself writing "probably", "should", "I assume" or "typically".
---

# Work on checked facts only

The owner reviews decisions, not guesses. An assumption that turns out wrong costs a rework cycle and
erodes trust; a check costs seconds. **Do not assume. Check it, or ask.**

## 1. Every claim has a status

Before you say it or build on it, know which of these it is:

| Status | What it is | What you may do |
|---|---|---|
| **Checked** | You observed it in this session: read the file, ran the command, ran a test or spike, read the library's source or docs, queried GitHub/the cluster | State it, with the evidence (file and line, command and output) |
| **Remembered** | You know it from training or from earlier in the conversation | Treat as unchecked. Library versions, APIs, flags and behaviour change; earlier states change |
| **Assumed** | You are filling a gap ("probably fires for bearer tokens too") | Never state or act on it |

Words that signal an assumption: *probably, should, presumably, typically, I believe, it seems, likely,
usually*. When you catch one in your own draft, stop and check it.

## 2. What must be checked (not remembered)

- **Library and framework behaviour**: what an event, annotation, default or API actually does in the
  version in `build.gradle`/`package.json`. Check the docs or source, or write a throwaway spike test and
  run it. Delete the spike afterwards.
- **The code as it is now**: read the file before editing or describing it; do not rely on how it looked
  earlier in the conversation, after a compaction, or after a formatter ran.
- **External state**: whether a PR is merged, a run passed, a release exists, a pod runs which image.
  Query `gh` or `kubectl`; a user's "merged" message is a claim, not a state.
- **Results**: "tests pass", "deployed", "fixed" are reported only after you ran the command and saw the
  output. If a check could not run, say so.
- **Names and paths**: grep for a symbol before saying it exists or is unused.

## 3. When you cannot check it, grill

If a fact is expensive to check, belongs to the owner (a product rule, a risk appetite, a preference), or
is a design choice with real alternatives, **do not pick silently. Grill.**

1. Use the `grilling` skill: numbered questions, one decision each, your recommended answer after each,
   worded so "yes" accepts it.
2. Separate what you checked (with evidence) from what you need decided. Give the owner the facts you
   gathered so the question is answerable.
3. Do not start the work that depends on the answer. Carry on with work that does not.
4. Record the settled answer where future sessions will find it (an ADR, a skill, `CLAUDE.md`), so it is
   not asked again and not reopened without the owner asking.

Cheap checks come first: if a ten-line spike or a `grep` answers the question, do that instead of asking.
Only decisions and unverifiable facts go to the owner.

## 4. When you were wrong

Say so plainly, name the claim, show what the check found, and fix what was built on it. Example from this
project: "bearer tokens never trigger a success event" was stated without checking; a spike test showed
Spring Security publishes `AuthenticationSuccessEvent` for every bearer request, and the design changed.
Do not defend an unchecked claim.

## 5. Quick self-check before you answer or act

- [ ] Every factual statement in my answer is Checked, and I can point to the evidence.
- [ ] Anything I could not check is labelled as unchecked, or turned into a question to the owner.
- [ ] I did not choose between real alternatives on my own; I recommended one and asked.
- [ ] I did not report a result I did not observe.
- [ ] Spikes and scratch files I made to check something are removed.
