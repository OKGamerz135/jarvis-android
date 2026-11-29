H1A-3B DECISION RECORD
Status: ACCEPTED as the approved planning reference (revision 3), by written owner
instruction of Sun 2026-11-29, 19:23 IST. This record does not independently
authorize implementation.

Status labels used below:
  DECIDED      confirmed by the owner
  PROVISIONAL  confirmed for planning, with a named condition that may change it
  CONDITIONAL  not final; becomes final only when stated evidence exists
  REVIEW REQUIRED, UNRESOLVED, BLOCKED, DEFERRED, NOT APPROVED as written

Adopted amendments referenced by this record
- Amendment A1 (stage branches and promotion): ADOPTED 2026-11-29.
- Amendment A2 (config parity includes the network-state source): ADOPTED
  2026-11-29.

Standing claims and limitations (apply to every H1a-3b stage report)
- 3.2 NOT VALIDATED.
- All providers are unguarded. Nothing is wired. The grep for references outside
  net/ is an observation; the formal grep is a 3b exit item.
- Not verified on a device: all Android behavior, DataStore with Okio 3.18.1,
  the OkHttp startup initializer, and the kotlin-stdlib 2.2.21 runtime.
- Physical-device testing is outstanding. No branch state from H1a onward is a
  release candidate.
- JVM and S1 prototype results are not Android evidence. Mutation results are
  evidence, not proof of correctness or security.

Stage status
- H1a-3b-1: NOT STARTED, NOT APPROVED.
- No H1a-3b stage is approved by this record.

D-01 N3, vetted address cap. PROVISIONAL.
  Decided: vet every returned address, drop IPv6, keep the first 3 allowed IPv4
  addresses in resolver order. Attempts are sequential, fast fallback is
  disabled, the connect timeout is 15 seconds.
  Any prohibited IPv4 address anywhere in the answer rejects the whole answer.
  No allowed IPv4 address left gives DNS_NO_IPV4.
  Worst case: 3 x 15 s = 45 s of sequential connect time, plus up to the read
  timeout per address for a TLS stall (the exact handshake bound is unverified).
  There is no total call deadline. OkHttp's call timeout is not used because it
  spans reading the response body and would cut long streaming replies.
  Provisional pending B-dns observations (A and AAAA record counts per provider
  hostname). B-dns runs after H1a-3b. The cap is a configuration constant and may
  change later together with its tests. The cap has no security purpose; it only
  bounds time.

D-02 Stage 3b-1, static-gate redesign. DECIDED in principle. NOT STARTED, NOT
  APPROVED.
  Confirmed scope: gates written as functions over a root directory;
  temporary-tree wiring fixtures (a violating file in a temporary tree must make
  the gate fail, a clean tree must pass); a role manifest for the existing five
  files; file NetGateTest.kt only.
  Gates that police files not yet present (the GuardConfig implementation count,
  the android.net rule, trust-construction) are deferred to the stages that
  introduce those files.
  Not folded into 3b-3. The exact scope is final only in the 3b-1 stage
  authorization.

D-03 TLS test CA. PROVISIONAL.
  Runtime keytool, a self-signed RSA-2048 anchor generated into a temporary
  directory at test time, no tracked key or keystore file. Pending validation of
  the harness in stage 3b-2, including keytool availability on the CI runner. If
  keytool is unavailable or unreliable, the stage stops and the method is decided
  again.

D-04 N1, Retry-After one-shot POST layer. CONDITIONAL, NOT VALIDATED.
  Relocation is adopted, as Rev 3 requires. The one-shot POST body layer is
  rejected conditionally.
  Confirmation means: R1, R1b and R8 pass with relocation and configuration
  alone, and no tested path shows a need for a resend protection that those two
  do not provide.
  Scope of that confirmation. Passing R1, R1b and R8 supports rejecting the
  one-shot layer only for the cases those tests exercise and within the scope of
  Rev 3. It is not a claim that retry-related protection is unnecessary in
  general, for untested paths, for other OkHttp versions, or on Android.
  Until that evidence exists, the rejection is not final and this record does not
  claim the layer is unnecessary. If the evidence shows a need, the one-shot
  layer returns to the plan for a new decision.

D-05 Config parity. DECIDED. Amendment A2 ADOPTED.
  The parity test's four permitted differences are the address policy, the
  resolver, the trust factory and the network-state source. All other
  configuration fields must match. JVM parity with a fake network-state source is
  not Android evidence.

D-06 Transport signature. REVIEW REQUIRED.
  The Transport interface, TransportResponse and the cancel handle are reviewed
  and approved before implementation (before 3b-3). The shape constrains H1b.

D-07 Mutation infrastructure. DECIDED.
  The 3a method is reused conceptually, not by reusing its files. The classifier
  is frozen, and synthetic tests of it are required, before any mutation results
  are produced. Mutation campaigns run per stage under their own approvals.

D-08 t14a and t14b seam rule. UNRESOLVED, REVIEW REQUIRED.
  S1 needed an overridable rawConnect. Rev 3 forbids a new internal test seam in
  main. Whether internal pure verification functions (called by production and
  tested directly) count as a seam is not decided and needs design review.

D-09 GuardedSocket. BLOCKED.
  No implementation until the 3b-6a design review is approved. D3 (the guarded
  socket must enforce destination validation) remains a stop condition.

D-10 Android and device validation. DEFERRED to Phase B.
  Phase B (Gate 1 and related checks) runs under its own authorizations. Nothing
  in H1a-3b shows Conscrypt behavior, SNI or ClientHello on a device, or
  bindSocket behavior.

D-11 n15d fast-forward of build-47-phase-c to b4be540. NOT APPROVED.
  Remains a separate decision. Nothing in this record, in Amendment A1 or in
  Amendment A2 authorizes it.

D-12 Stage branch workflow. DECIDED. Amendment A1 ADOPTED.
  Strict per-commit CI validation, fast-forward promotion only to the exact
  individually validated SHA, no rebasing or history rewriting of stage
  branches, stop if the approved base advances, and a separate explicit
  promotion authorization.

Other items from the report that remain open and are not decided here
  Per-stage mutation timing for each stage, scope of test-support helpers
  (TLS server helper), and handling of t22a and t22b. See the S1 inventory notes.
