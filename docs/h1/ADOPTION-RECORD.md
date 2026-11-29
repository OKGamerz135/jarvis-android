H1A-3B GOVERNANCE ADOPTION RECORD

Owner decision: written instruction of Sun 2026-11-29, 19:23 IST.

Adopted
- Amendment A1, Stage Branches and Promotion (final revision, as reviewed).
- Amendment A2, Config Parity Includes Network-State Source (final revision, as
  reviewed). Permitted parity differences: address policy, resolver, trust
  factory, network-state source. All other configuration fields must match.
  JVM fake-source testing must not be presented as Android validation.

Accepted as reference documents (they do not independently authorize implementation)
- H1a-3b Decision Record, revision 3 (approved planning reference).
- Corrected S1 Inventory, revision 3 (approved inventory reference).

Reference insertions for Rev 3 (the original Rev 3 text is preserved, not edited)
- At "Rules for every stage": "See Amendment A1 (adopted 2026-11-29), which
  amends the clause 'Commits go only to build-47-phase-c'."
- At section 4, "JVM test strategy": "See Amendment A2 (adopted 2026-11-29),
  which adds the network-state source to the parity-allowed differences."

Not authorized by this adoption
- n15d fast-forward of build-47-phase-c to b4be540: NOT APPROVED.
- H1a-3b-1: NOT APPROVED, NOT STARTED.
- No code change, test, build, commit, branch creation, CI run, mutation
  campaign, PR, merge, tag, release or publish.

Standing claims
- 3.2 NOT VALIDATED.
- All providers are unguarded. Nothing is wired.
- Not verified on a device: all Android behavior, DataStore with Okio 3.18.1, the
  OkHttp startup initializer, and the kotlin-stdlib 2.2.21 runtime. Physical-device
  testing is outstanding. No branch state from H1a onward is a release candidate.
- JVM results are not Android evidence. Mutation results are evidence, not proof.
