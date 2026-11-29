S1 TEST INVENTORY, CORRECTED (appendix to the H1a-3b decision record)
Status: ACCEPTED as the approved inventory reference (revision 3), by written
owner instruction of Sun 2026-11-29, 19:23 IST. It does not independently
authorize implementation.
Source: the 64 @Test methods in the S1 prototype GuardTests.kt. 64 unique IDs.

Disposition                   Count   Tests
Ported in 3a                    5     t01a t02a t04a t04b t04d
Reshaped in 3a                  5     t12c t12d t12e t12f t13
Blocked                         1     t05c
Characterization/source-only    1     t12h
Deferred to a 3b stage         52     allocation below
Total                          64     5 + 5 + 1 + 1 + 52 = 64

Deferred allocation   Count   Tests
3b-4                    6     t02d t03a t09a t09c t09d t09e
3b-5                   11     t05a t06c t08a t08b t08c t08d t08e t08f t11b t15a t15b
3b-6b                   7     t02b t03b t14a t14b t14c t16a t16b
3b-7                   28     t01b t02c t04c t05b t05d t05e t06a t06b t06d
                              t07a t07b t07c t07d t07e t07f t07g t07h t09b
                              t10a t10b t10c t10d t11a t12a t12b t17a t22a t22b
Deferred total         52     6 + 11 + 7 + 28 = 52

Each of the 64 IDs appears in exactly one disposition above. No ID is assigned
twice.

Six NEW 3b wiring tests (NOT S1 IDs, NOT counted in the 64; names provisional)
  1. wiring for t12c (network change between resolution and connection)  stage 3b-7
  2. wiring for t12d (checkpoint 1, socket creation)                     stage 3b-6b
  3. wiring for t12e (checkpoint 2, before connect)                      stage 3b-6b
  4. wiring for t12f (checkpoint 3, during connect)                      stage 3b-6b
  5. wiring for t13 (every violation poisons the context)                stage 3b-7
  6. inverse test replacing t12h (a change at C4 stops the request before the
     first byte)                                                          stage 3b-5
These six are new tests that follow from the 3a reshaping and from Rev 3's C4
checkpoint. They are not part of the S1 file and do not change the 64.

Notes
- t05c stays blocked: a JDK TLS server cannot produce an unsolicited ALPN
  selection. It is source-verified only.
- t12h characterizes a gap (no check after the TCP connect) that Rev 3's C4
  checkpoint closes. It is not ported.
- t14a and t14b are allocated to 3b-6b but remain subject to D-08 (seam rule).
- t22a and t22b are allocated to 3b-7. They need a handling decision because the
  production connect timeout is 15 s; the plan is a config-flag assertion plus a
  test-local control with a short timeout.
- This corrects earlier figures. The earlier "53 deferred" included t12h. The
  earlier allocation of 58 counted the five reshaped tests a second time.
- Tests that run on the JVM harness are JVM evidence only, not Android evidence.
