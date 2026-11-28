# H1a-3a mutation campaign: consolidated evidence report (DRAFT, not committed)

This is mutation evidence against single-line mutants of five pure-logic classes. It is **not proof of correctness or security**, and it says nothing about Android behavior.

## 1. Result

| | Count |
|---|---|
| Defined mutants | 69 |
| Excluded (never counted as killed) | 6: MH2, MH8, MA3, MA4, MA7 (equivalent, by code reading only); MN6 (unobservable) |
| Executable | 63 |
| **Killed** | **63** |
| **Survived** | **0** |
| Distinct behaviors among executable | 62 (MN15 and MN17 are duplicate behavioral targets) |

MN15 (delete `if (finished) return`) and MN17 (delete `finished = true`) disable the same post-C4 short-circuit. n27 fails identically for both (`GuardViolation: NETWORK_CHANGED`, `NetworkSnapshotTest.kt:330`). They are two line-targeted kills of one behavior, not independent evidence. Behavior level: 62 distinct, 62 killed.

## 2. Provenance

- Base: `17330dbb857f1b98ab845c7896a60d746d37fa5e` (`build-47-phase-c`). The mutants are patches against its five `net/` main files.
- Approval B (63 executable mutants): scratch branch `scratch/h1a-3a-mutation`, tip `b82ed2ace223fa22caa336ed1a1e93b38c67849b`. Patches, registry, scripts, classifications are on that branch.
- Runs: `46155669502` (cancelled, unused), `46156440495` (attempt 1, 63 mutants + controls, commit `3e8ac22`), `46158803299` (rerun of 6 mutants, commit `00fcb1f`).
- n15d: commit `b4be540e16242f49c8083f504ab574f3e32f682b` on `h1a-3a-mc10-n15d`; ordinary CI run `46178607941` (1,233 tests, 0 failures, 71 files; install-matrix API 31/32/33/36 green).
- MC10 rerun: branch `scratch/h1a-3a-mc10-rerun`, commit `60c73cf4e2aca4034935226609abcb36db8b4786`, CI run `46180265644`, job `141088004260`.
- MC10 patch SHA-256 (identical in Approval B and the rerun, matching the frozen registry): `b8688e0fb6d19046e15b4378b5c74a544468bc63fc691d7a60a0ca4f9d87003d`.

## 3. Controls

- Approval B: unmutated full suite at `17330db`: 1,232 tests, 0 failures, 0 errors, 0 skipped, 71 files. Per-mutant controls over `dev.jarvis.assistant.net.*`: 48 tests, 0 failures, repeated in every job. Mutated runs had the same 48 tests.
- Concurrency baselines (n18, n14, n15c): 30 of 30 passes each, same runner as their mutant runs.
- MC10 rerun control at `b4be540`: 49 `net` tests, 0 failures; n15d passed.

## 4. Approval B outcome and the MC10 history (both preserved)

Approval B recorded **62 killed, 1 survived (MC10)**. MC8 and MC9 were 30 of 30 killed; MC10 was 0 of 30 with n15c as its only designated test. That result stands as recorded.

The MC10 mutation permits one interleaving: the registering thread reads the poison flag as clear, the violating thread then poisons and drains an empty list, and the registering thread adds its resource afterwards. The resource is never closed. n15c could not reach this window.

After the read-only investigation, n15d was added (test-only, `b4be540`). It holds the context's private monitor (reached by reflection on `lock`), parks the registering thread on it, poisons the context on the test thread, and releases the monitor. All waits are bounded (30 s) and the registering thread is joined on every path.

MC10 rerun result (one run): unmutated control passed (n15d passed). With the original MC10 patch, **n15d failed with the expected signature**: `AssertionError: [MC10] the racing resource must be closed exactly once expected:<1> but was:<0>`, `GuardCtxTest.kt:183`. Collateral: n15c, `(iteration 90) expected:<1> but was:<0>`, `:137`. MC3 was not involved.

**Designation:** n15d is MC10's primary detector (deterministic by design; observed once). n15c is a supplemental stress test and is **timing-dependent**. Its 30 of 30 non-detection under Approval B is specific to that protocol (one single-test JVM per run, so a cold JIT and no other tests in the JVM). In the rerun it detected the mutant at iteration 90 inside a JVM that had run other tests first. The difference is likely related to JVM state or timing, but that is a hypothesis and was not tested. Neither result is a general reliability claim about n15c.

n15d's determinism is argued from the design (the monitor ordering, no sleeps). It has been observed in one mutant run and one baseline pass in CI, plus 15 of 15 local baseline class runs (non-authoritative).

## 5. Exclusions

| ID | Reason | Basis |
|---|---|---|
| MH2 | equivalent (empty last label already rejected at `HostRule.kt:29`) | code reading |
| MH8 | equivalent (unreachable after `:33`) | code reading |
| MA3, MA4 | equivalent (the 19-entry table is disjoint, so precedence cannot matter) | code reading |
| MA7 | equivalent (every valid table entry is aligned) | code reading |
| MN6 | unobservable (production types have no address field; n23's address loop is vacuous) | structural |

The equivalence proofs were never executed. Excluded mutants are never counted as killed.

## 6. Collateral failures

Collateral never decided a verdict. 38 deterministic mutants had at least one other test also fail, 122 collateral failures in total (maximum 8, for MC2). 22 deterministic mutants had none (including MH1, MH3–MH7, MH10, MC5, MC7, MC11, MN7–MN12, MN14–MN17, MR1, MR2). Per-mutant lists are in `final-classification.json` (Approval B) and `results/`.

## 7. Infrastructure incidents and classifier correction history

1. Run `46155669502` was cancelled: runner artifacts cannot be downloaded from the review session, so results are read from `@@` JSON lines printed in job logs. None of that run's mutant outcomes were readable and none are used.
2. A false failure on MC11: the first hunk check used `git diff -U0`, which splits that edit in two. It now counts hunks in the stored patch. Not a mutation result.
3. The first classifier mis-parsed Gradle's `ExceptionType: message` prefix and the `app//` stack-frame prefix, producing false WRONG-FAILURE labels (23 mutants). The parsing was fixed without changing any frozen signature. The classifier was corrected after results were seen, so confirmation bias is a risk. Each verdict can be audited against the observed values in `final-classification.json`.
4. MAR04 and MN16 had unmutated-control infrastructure failures in attempt 1 (no test results; cause not captured, not claimed). Both passed cleanly on attempt 2.
5. MN7's failing line was not captured in attempt 1 (parser). MN7, MN12, MN15 and MN17 were rerun for line evidence (attempt 2). Attempt 1 remains on record.
6. A local compile-and-test pre-check was run outside CI (non-authoritative): all 63 mutants compiled with Kotlin 2.0.21; test runs for 8 mutants were stopped and not used.

## 8. Limitations and claims

- **3.2 NOT VALIDATED.** All providers are unguarded and nothing is wired; the earlier grep for references outside `net/` is an observation, not verification.
- Not verified on a device: all Android behavior, DataStore with Okio 3.18.1, the OkHttp startup initializer, and the kotlin-stdlib 2.2.21 runtime. Physical-device testing is outstanding, and no branch state from H1a onward is a release candidate.
- Kills show only that the designated test fails against that single-line mutant. They do not show the tests are adequate, the guard design is correct, or the code is secure.
- Concurrency tests (n14, n15c, n18) give no detection-reliability claim. 30 of 30 clean baselines bound the flake rate at roughly 9.5% at 95% confidence, assuming independent runs.
- IANA special-purpose registry data came through a summarizing fetch tool (no raw bytes or hashes). 198.18.0.0/15 fake-IP compatibility, Alibaba 100.100.100.200, and 239/8 scoping are unverified. The IPv6 registry was not reviewed: all IPv6 is rejected as NOT_IPV4 by D1, which makes a registry review behaviorally moot; IPv4-mapped behavior on Android libcore is unverified.
- Excluded-mutant equivalence is by code reading only.
- n15d couples to the private field name `lock` by reflection; a rename fails loudly.
