H1 IMPLEMENTATION PLAN, REVISION 3
AMENDMENT A1: STAGE BRANCHES AND PROMOTION

Status: ADOPTED. Adopted by written owner approval of Sun 2026-11-29, 19:23 IST,
as drafted in its final revision (draft revision 3). Rev 3 is not overwritten;
the original Rev 3 text is preserved and this amendment is referenced from it.

1. What this amends
Rev 3, "Rules for every stage", reads:
  "Commits go only to build-47-phase-c, only touch files on the approved list,
   and each passes CI on its own. No history rewrite, no force-push, and C3a
   b8a5a22 stays untouched. A file outside the list stops the stage."
Only the clause "Commits go only to build-47-phase-c" is amended. Every other
clause stands unchanged, including the approved-file-list rule, "each passes CI
on its own", "no history rewrite, no force-push", and "C3a b8a5a22 stays
untouched".

2. Why
build.yml runs only on push to main, on pull requests to main, and by
workflow_dispatch. A push to build-47-phase-c starts no CI. Under the current
wording, a commit is on the branch before CI has seen it. If it then fails,
history cannot be rewritten, so the failing commit stays permanently and the
rule "each passes CI on its own" cannot be met.

3. Amended rule
3.1 A stage branch may be created from the approved base. The stage
    authorization names the approved base SHA and the stage branch name.
3.2 Stage commits are made on the stage branch as ordinary new commits. They
    touch only files on the approved list for that stage.
3.3 Strict per-commit validation. Every commit intended for promotion must be
    validated individually at its exact SHA. That means: the commit is pushed to
    the stage branch as its tip, CI is dispatched on the stage branch, and the
    run is recorded against that exact SHA before the next commit is pushed. A
    stage with several commits is therefore validated one commit at a time. A
    result recorded for a later tip does not validate an earlier commit.
    No unvalidated commit may be included in a promotion. A fast-forward
    promotes every commit between the base and the target SHA, so every one of
    those commits must have its own recorded passing run.
3.4 Promotion operation. The operation that advances build-47-phase-c must be a
    fast-forward to the exact SHA that passed CI. For the promotion operation
    only, no merge commit, rebase, squash or cherry-pick is used. The target must
    be a validated SHA, never a later unvalidated tip. This clause governs the
    promotion operation. It does not describe how stage commits are authored
    (see 3.2), and it does not loosen 3.6: rebasing, amending, squashing or
    otherwise rewriting the history of a stage branch remains prohibited.
3.5 Promotion requires a separate, explicit written approval that names the
    stage and the exact SHA. A completed stage, or a passing CI run, does not
    authorize promotion.
3.6 No force-push and no history rewrite, on build-47-phase-c or on any stage
    branch. This includes rebase, amend, squash and reset-and-rewrite of a stage
    branch. No branch is deleted or cleaned up without a separate approval.
3.7 Stage branches are retained as evidence after promotion. They are deleted
    only after a separate written approval that names the branch.
3.8 Stop on base movement. If build-47-phase-c advances after the stage branch
    was created, the stage stops. The stage branch is not rebased. The work is
    reported as it stands, and a new written instruction is requested. A
    promotion that would not be a fast-forward is not permitted under this
    amendment.
3.9 A stage branch is not a release candidate, and creating one authorizes
    nothing else.

4. Promotion checklist
A promotion request is complete only when every field below is filled in. An
incomplete checklist is not submitted for approval. Where a value cannot be
obtained reliably, the field is marked "UNAVAILABLE" with the reason. It is
never guessed.

  Stage name:                                     ______________________
  Approved base SHA:                              ______________________
  Stage branch name:                              ______________________
  Exact candidate SHA (promotion target):         ______________________
  Current build-47-phase-c SHA, read immediately
    before promotion:                             ______________________
    (must equal the approved base SHA, else 3.8 applies and the stage stops)
  Base-to-candidate commit range (every commit, in order, oldest first):
                                                  ______________________
  Approved file list (as authorized):             ______________________
  Complete diff, base to candidate (file names with status):
                                                  ______________________
  Confirmation the complete diff contains only the authorized changes and no
    file outside the approved list:               [ ] confirmed
  Workflow file version used for CI (the git blob SHA of
    .github/workflows/build.yml at the candidate commit; mark UNAVAILABLE if it
    cannot be obtained):                          ______________________

  Per-commit validation (every commit from base to candidate, in order):
    #  Commit SHA        CI run ID     Run head SHA matches   Result (each job)
    1  ______________    __________    [ ]                    ______________
    2  ______________    __________    [ ]                    ______________
    (add rows as needed; the last row's commit SHA equals the candidate SHA)

  Base unchanged since branch creation:                       [ ] confirmed
  Fast-forward eligibility (the approved base is an ancestor of the candidate,
    and the range above is the only thing between them):      [ ] confirmed
  Every commit in the range has its own passing run recorded: [ ] confirmed
  No history rewrite or force-push occurred on the stage branch: [ ] confirmed
  Evidence report delivered, with the standing claims of the stage: [ ] confirmed
  Separate explicit promotion authorization (quote or reference): ____________

5. What this amendment does not change
Each stage still needs its own explicit written approval naming it. No stage
authorizes the next. A file outside the approved list still stops the stage. No
pull request, merge, tag, release or publish is authorized by this amendment.

6. Evidence this relies on (observations, not new claims)
- build.yml triggers, as read at 17330db.
- The H1a-3a commits were pushed to build-47-phase-c and each was then
  dispatched manually (runs 46093660151, 46094532983, 46095270357, all success).
- The n15d commit b4be540 was validated on its own branch (run 46178607941).
- Rev 3 states, and marks as not verified there, that a dispatch with --ref uses
  the branch's copy of build.yml. The n15d run is consistent with that. The blob
  SHA of build.yml at the candidate commit identifies the file version in the
  commit, which is the version the dispatch is expected to use. Whether GitHub
  executed exactly that version is the point Rev 3 marks as not verified.
- The required checks listed in the main-branch ruleset are test, dev-build and
  install-matrix 31, 32, 33 and 36. Which jobs must pass for a stage run is
  confirmed in the stage authorization.

7. Approval
Approved by: project owner, by written instruction   Date: Sun 2026-11-29, 19:23 IST
Amendment A1 adopted: [x] yes  [ ] no  [ ] yes, with the changes written below
Changes: none.
