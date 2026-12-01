package dev.jarvis.assistant.net

/**
 * The configuration the guarded transport is built from (H1a-3b-3). It has exactly two members.
 * More arrive only with the code that uses them: the resolver with the guarded DNS stage and the
 * trust choice with the client stage. Timeouts, the vetted-address cap and client flags are not
 * members. They are constants of the stage that builds the client.
 *
 * [networkState] is the network-state source of Amendment A2. It is the one allowed parity
 * difference in that dimension and is not a general-purpose injection point. The production
 * configuration uses the platform-backed source. The checkpoint logic that reads it is the same
 * production code in every configuration.
 *
 * There is exactly one implementation in main, [ProductionGuardConfig]. The test configuration
 * lives in the test sources.
 */
internal interface GuardConfig {
    val addressPolicy: AddressPolicy
    val networkState: NetworkStateSource
}

/**
 * The production configuration. It is built from the concrete [AndroidNetworkSnapshot] and has no
 * other constructor, no setter and no factory. Nothing constructs it in this stage.
 */
internal class ProductionGuardConfig(snapshot: AndroidNetworkSnapshot) : GuardConfig {
    override val addressPolicy: AddressPolicy = ProductionAddressPolicy
    override val networkState: NetworkStateSource = snapshot
}
