package id.anargya.veacontrol.work

import id.anargya.veacontrol.data.ProfileRepository

/**
 * Minimal health probe for a saved profile. Returns true when the server is considered
 * reachable. The default implementation performs no network I/O (so it never raises false
 * alarms); wiring a real SSH banner check is left as an explicit, testable upgrade.
 *
 * ponytail: replace with a real SSH banner/TCP probe when background checks are enabled;
 * keep returning a definite value (never guess "down").
 */
interface HealthProbe {
    suspend fun isHealthy(profileId: String): Boolean
}

class NoopHealthProbe(
    private val profiles: ProfileRepository
) : HealthProbe {
    override suspend fun isHealthy(profileId: String): Boolean =
        profiles.load().any { it.id == profileId }
}
