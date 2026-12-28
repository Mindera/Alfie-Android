---
name: alfie-arch-review
description: Find the one architecture problem most worth fixing, research it first-hand, and file it as a tracker issue.
disable-model-invocation: true
---

# Alfie architecture review

Surface architectural friction and propose **deepening opportunities**: refactors that turn shallow modules into deep ones. The aim is testability and AI-navigability.

This command is _informed_ by the project's domain model and built on a shared design vocabulary:

- Call the Skill tool with "codebase-design" for the architecture vocabulary (**module**, **interface**, **depth**, **seam**, **adapter**, **leverage**, **locality**) and its principles (the deletion test, "the interface is the test surface", "one adapter = hypothetical seam, two = real"). Use these terms exactly in every suggestion, and don't drift into "component," "service," "API," or "boundary."
- The domain language in `GLOSSARY.md` gives names to good seams; ADRs in `docs/adr/` record decisions this command should not re-litigate.

When the `codebase-design` call fails, stop there and write no result file.

## Arguments

- `--unattended`: no human is present. Every step that would ask takes the first option it offers and reports where it landed. The run ends on the [result file](#result-file).

## Process

### 1. Explore

**Scope before you scan: YAGNI.** Deepening a module pays off by making future changes to it easier, so put extra weight on the parts of the codebase that have recently changed. Decide *where* to look before you look:

- If the user named a direction (a module, a subsystem, a pain point), take it, and skip the inference below.
- Otherwise, walk back a good stretch of the commit history (`git log --oneline`) to find the codebase's hot spots, the files and areas that keep coming up, and let those paths pull your attention first. If the changes are scattered with no clear hot spot, widen the net.

Read the project's domain glossary (`GLOSSARY.md`) and any ADRs in the area you're touching first.

Then spawn a sub-agent to walk the codebase. Don't follow rigid heuristics; explore organically and note where you experience friction:

- Where does understanding one concept require bouncing between many small modules?
- Where are modules **shallow**, with an interface nearly as complex as the implementation?
- Where have pure functions been extracted just for testability, but the real bugs hide in how they're called (no **locality**)?
- Where do tightly-coupled modules leak across their seams?
- Which parts of the codebase are untested, or hard to test through their current interface?

Apply the **deletion test** to anything you suspect is shallow: would deleting it concentrate complexity, or just move it? A "yes, concentrates" is the signal you want.

**Done when**: every hot spot has yielded a named candidate or an explicit pass, and every candidate called shallow carries its deletion-test verdict.

### 2. Pick one

One winner: the candidate with the strongest evidence, such as a defect you can reproduce, a deletion test that concentrates, or call sites you have counted. A live defect outranks latent friction. Take the one you can prove now over the one that looks biggest: a candidate passed over resurfaces next run.

Give the winner a **recommendation strength**: `Strong`, `Worth exploring` or `Speculative`.

Say in one sentence why this candidate and not the runner-up, naming the runner-up. The sentence goes into the issue, where the next run reads it.

**Done when**: the winner is named with its strength and its one-sentence why.

### 3. Check the tracker

The tracker is the only memory between runs. Check it before researching: a match ends the run cheaply.

Follow `docs/agents/issue-tracker.md`, with one exception: a review has no Jira ticket, so its body opens on the Header, with no `Jira:` line.

Read the earlier reviews, the open and recently closed `[Architecture Review]` issues. When `.arch-review/prior-reviews/index.json` is present it lists them with their fingerprints, and `.arch-review/prior-reviews/<number>.json` holds one review in full, with its comments: open that file only for a review the winner matches. Otherwise read the tracker with `gh`. An issue closed as completed was **fixed**; one closed as not planned was **rejected**.

Compute the winner's **fingerprint**: `<slug>@<path to the seam, from the repo root>`, e.g. `error-seam@data/src/main/java/com/mindera/alfie/data/product`. Reuse the slug of an earlier review that names the same shape on that path. Week N counts from the first issue carrying that fingerprint, so a fresh filing is week 1.

A **match** is the same seam path, or the same shape under another slug or a neighbouring path. In doubt, it is a match: a comment costs less than a duplicate issue.

Take the first branch that matches:

- **An open issue** → comment `Still present at HEAD <sha> — week N`, name what decayed since with counts (new call sites on the bad shape), and stop. From week 3, say plainly that it is structural.
- **A rejected issue** → the team decided. Stop, and report the issue and the reason it gave.
- **A fixed issue** → a regression. Continue, carrying the commit that closed it (`git log --grep '#<n>'`) and what reintroduced the shape.
- **No match** → continue.

Before posting a comment, show the issue it lands on and the exact text, then offer: post, edit, or skip.

**Done when**: the run has stopped, or the winner is confirmed new or a regression.

### 4. Research the winner

The winner alone, exhaustively. No human grills this candidate, so the research does.

Open every file yourself. A sub-agent's count is a lead to check. Every `file:line` reaching the issue is confirmed **first-hand**.

Establish:

- The defect, proven reachable or unreachable by tracing the real path.
- The tests that cross the seam, the ones that would break, and the ones that become writable once it moves.
- The call-site count the leverage claim rests on.
- Prior art: `git log -S` on the key symbols, plus the earlier reviews. A shape that drifted names the commit that introduced it. A shape that was chosen takes the deliberate branch below.

**Research disproves the winner** → take the runner-up: recompute the fingerprint, rerun step 3, then research it. One fallback only. If that falls too, file nothing and report both picks with what disproved each.

**The shape is deliberate** → the fix is a comment. Propose one line at the exact `file:line` giving the reason the shape is correct, so the next run reads it and moves on.

**Done when**: every `file:line`, count and verdict in the Establish list has been opened and confirmed first-hand.

### 5. File

One issue, titled `[Architecture Review] <names the deepening>`, its body per [ISSUE-FORMAT.md](ISSUE-FORMAT.md). Every step 4 finding lands in a section of the body or in one of step 4's branches.

Before publishing, name the surface and the title, then offer: publish there, publish to a different surface, or hold and print the body.

Write the body to a file and pass it by path (`gh issue create --body-file`), so Mermaid fences and backticks arrive intact.

Apply the triage labels per `docs/agents/triage-labels.md`: open design decisions need a human, a fully specified issue is agent-ready.

**Done when**: every step 4 finding has reached its section or its branch, and the issue URL is reported, or the body printed where that was the choice.

## Result file

Under `--unattended`, the last act of every run, wherever it stops, is to write `.arch-review/result.json`:

    {"outcome": "filed" | "commented" | "nothing", "issue": <number, URL or null>, "fingerprint": "<the winner's, or null>", "reason": "<one sentence>"}

- `filed`: a new issue exists.
- `commented`: the run ended on a comment.
- `nothing`: neither.

When a tracker write fails or is denied, leave the file unwritten: its absence fails the run.
