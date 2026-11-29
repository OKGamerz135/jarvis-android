H1 IMPLEMENTATION PLAN, REVISION 3
AMENDMENT A2: CONFIG PARITY INCLUDES THE NETWORK-STATE SOURCE

Status: ADOPTED. Adopted by written owner approval of Sun 2026-11-29, 19:23 IST,
as drafted in its final revision (draft revision 2). Rev 3 is not overwritten;
the original Rev 3 text is preserved and this amendment is referenced from §4.

1. What this amends (Rev 3, section 4, "JVM test strategy")
Current wording that names the allowed differences:
  (a) Opening paragraph: "...a parity test proves the test client differs from
      the production client only in policy, resolver and trust."
  (b) "How tier R stays honest", item 1: TestGuardConfig is "a policy that allows
      loopback only, a fixed resolver that maps a name such as api.example.test to
      127.0.0.1, and a trust store holding the generated test CA."
  (c) Item 3: "Parity test. Build a client from each config and assert they are
      identical in every field except the address policy, the resolver and the
      trust factory. A mutation that changes one production flag must fail the
      config test."

2. Why
GuardedHttp takes its network-state source from the configuration. In production
the source is backed by AndroidNetworkSnapshot, the only file that imports
android.net. The project's unit-test dependencies at 17330db do not include an
Android runtime emulator. The existing JVM test environment does not currently
provide a validated Android runtime for exercising AndroidNetworkSnapshot.
Android stub behavior in this test environment has not been experimentally
validated for this purpose, and this amendment does not rely on it. A test
configuration therefore supplies a different network-state source: a scripted
fake implementing the NetworkStateSource interface.

3. Replacement wording (in force as of adoption)
3.1 In (a), "only in policy, resolver and trust" reads:
    "only in policy, resolver, trust and network-state source".
3.2 In (b), after the trust store, add: "and a scripted network-state source
    (a fake implementing NetworkStateSource) in place of the source backed by
    AndroidNetworkSnapshot."
3.3 (c) reads:
    "Parity test. Build a client from each config and assert they are identical
    in every field except exactly four: the address policy, the resolver, the
    trust factory and the network-state source. All other configuration fields
    must match. A mutation that changes one production flag must fail the config
    test."
3.4 New item after (c):
    "Network-state source rules. (i) The production configuration's source is
    backed by AndroidNetworkSnapshot, and a static gate in the stage that
    introduces that file asserts it. (ii) The test configuration's source
    implements only the NetworkStateSource interface and adds no member. (iii)
    The checkpoint logic (NetworkSnapshot, C0 to C4) is the same production code
    in both configurations; only the values it reads differ. (iv) The parity test
    does not compare the two sources' values, and no claim about Android network
    behavior follows from a test that uses the fake."

4. The four allowed differences (exhaustive)
  - address policy
  - resolver
  - trust factory
  - network-state source
Any other difference fails the parity test.

5. What this amendment does not change
It adds exactly one allowed difference. It does not allow any other field to
differ, does not change the production configuration, and does not weaken the
rule that main has no flag, switch or seam that lowers a restriction. It does
not authorize any stage, file or code change.

6. Limits
JVM parity with a fake network-state source is not Android evidence. A parity
test with a fake source shows the JVM client is otherwise identical to the
production client. It says nothing about AndroidNetworkSnapshot's field mapping,
which stays unverified until Phase B. 3.2 stays NOT VALIDATED.

7. Approval
Approved by: project owner, by written instruction   Date: Sun 2026-11-29, 19:23 IST
Amendment A2 adopted: [x] yes  [ ] no  [ ] yes, with the changes written below
Changes: none.
