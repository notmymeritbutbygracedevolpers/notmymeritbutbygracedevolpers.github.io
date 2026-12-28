package app.printnest.hub.data

import app.printnest.core.data.Vault
import app.printnest.core.hub.Hosts
import app.printnest.core.hub.Portal
import javax.inject.Inject
import javax.inject.Singleton

/** What somebody types into the page of a portal to sign in. */
data class Login(val user: String, val password: String)

/** The logins of the portals. Each belongs to one computer, is locked with the key of the phone, and is only filled in there. */
@Singleton
class Logins @Inject constructor(private val vault: Vault) {
    /** The login for the page at [address], or null when there is none or the page is not safe. */
    suspend fun of(address: String): Login? {
        val host = Hosts.of(address)
        if (!Hosts.mayFill(address, host)) return null
        val password = vault.get("login.$host.password") ?: return null
        return Login(vault.get("login.$host.user").orEmpty(), password)
    }

    suspend fun keep(address: String, login: Login) {
        val host = Hosts.of(address)
        if (!Hosts.mayFill(address, host)) return
        vault.put("login.$host.user", login.user)
        vault.put("login.$host.password", login.password)
    }

    suspend fun forget(host: String) = vault.forget("login.$host.")

    /** The computers for which a login is kept. */
    suspend fun hosts(): Set<String> = vault.names().filter { it.startsWith("login.") && it.endsWith(".password") }.map { it.removePrefix("login.").removeSuffix(".password") }.toSet()

    suspend fun has(portal: Portal): Boolean = portal.host.isNotEmpty() && portal.host in hosts()
}
