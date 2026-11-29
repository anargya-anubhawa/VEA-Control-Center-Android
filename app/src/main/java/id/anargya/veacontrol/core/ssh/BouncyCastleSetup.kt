package id.anargya.veacontrol.core.ssh

import net.schmizz.sshj.common.SecurityUtils
import java.security.Provider
import java.security.Security

/**
 * Android ships a crippled "BC" provider (no X25519/Ed25519), so SSHJ's default provider
 * lookup throws `NoSuchAlgorithmException: X25519 for provider BC`. The full BouncyCastle
 * jar is already a transitive dependency, so install it and point SSHJ at it.
 *
 * The real BC is renamed to avoid clashing with the platform stub; services are forwarded
 * to the genuine instance, so all algorithms stay available.
 */
internal object BouncyCastleSetup {
    private const val PROVIDER_NAME = "BC-vea"

    @Volatile
    private var installed = false

    fun ensureInstalled() {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val bc = createBouncyCastle()
            if (bc != null && Security.getProvider(PROVIDER_NAME) == null) {
                Security.addProvider(RenamedProvider(bc, PROVIDER_NAME))
            }
            if (Security.getProvider(PROVIDER_NAME) != null) {
                SecurityUtils.setSecurityProvider(PROVIDER_NAME)
            }
            installed = true
        }
    }

    private fun createBouncyCastle(): Provider? = runCatching {
        Class.forName("org.bouncycastle.jce.provider.BouncyCastleProvider")
            .getDeclaredConstructor()
            .newInstance() as Provider
    }.getOrNull()

    private class RenamedProvider(
        delegate: Provider,
        name: String
    ) : Provider(name, 1.0, delegate.info) {
        init {
            // Copy the service table; the provider instance only needs to resolve algorithms.
            for (type in delegate.services.map { it.type }.distinct()) {
                runCatching { put(type, delegate.getProperty("Alg.Alias.$type.X25519")) }
            }
            for (service in delegate.services) {
                runCatching {
                    putService(DelegatingService(this, delegate, service))
                }
            }
        }
    }

    private class DelegatingService(
        provider: Provider,
        private val delegate: Provider,
        private val source: Provider.Service
    ) : Provider.Service(provider, source.type, source.algorithm, source.className, null, null) {
        override fun newInstance(constructorParameter: Any?): Any =
            delegate.getService(source.type, source.algorithm)!!.newInstance(constructorParameter)

        override fun supportsParameter(parameter: Any?): Boolean =
            delegate.getService(source.type, source.algorithm)?.supportsParameter(parameter) ?: false
    }
}
