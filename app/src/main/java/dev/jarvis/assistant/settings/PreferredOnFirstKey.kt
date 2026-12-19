package dev.jarvis.assistant.settings

/**
 * When the user saves a key for a provider and no OTHER provider has a usable key yet, that provider becomes the
 * preferred one, so the first chat after setup just works. If another provider already has a usable key the choice
 * is left alone: switching away from a working provider would be a surprise. A provider the user disabled is never
 * made preferred. Nothing here touches networking, keys or failover.
 */
object PreferredOnFirstKey {
    fun apply(settings: JarvisSettings, saved: AiProvider, otherProviderHasUsableKey: Boolean): JarvisSettings =
        if (!otherProviderHasUsableKey && settings.provider != saved && saved !in settings.disabledProviders) {
            settings.copy(provider = saved)
        } else {
            settings
        }
}
