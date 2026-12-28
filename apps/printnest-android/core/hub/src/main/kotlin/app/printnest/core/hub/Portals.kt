package app.printnest.core.hub

/** A page inside a portal that is needed often. */
data class Shortcut(val title: String, val address: String)

/** A web site or an app that the agent works with. Logins are never part of this list: they are typed once on the phone. */
data class Portal(
    val id: String, val title: String, val about: String, val address: String = "", val shortcuts: List<Shortcut> = emptyList(), val color: Int = 0xFF1565C0.toInt(),
    /** The insurer whose policies are found there. */
    val insurer: String = "",
    /** Opened when it is installed. The number leads to its page in the store otherwise. */
    val app: String = "",
    /** Where to go after the login, in the words of the portal's own menu. */
    val steps: List<String> = emptyList(),
) {
    val host: String get() = Hosts.of(address)
    val isApp: Boolean get() = address.isEmpty()
}

object Hosts {
    /** The computer that an address leads to, in small letters. Empty when it is no web address. */
    fun of(address: String): String = Regex("^https?://([^/?#:@]+)(?::\\d+)?(?:[/?#]|$)", RegexOption.IGNORE_CASE).find(address.trim())?.groupValues?.get(1)?.lowercase()?.trimEnd('.').orEmpty()

    /** A login belongs to exactly one computer, and it is only filled in over a safe connection. */
    fun mayFill(address: String, host: String): Boolean = host.isNotEmpty() && address.trim().lowercase().startsWith("https://") && of(address) == host
}

object Portals {
    private const val ATOM_LIST = "https://atompro.starhealth.in/renewal?appliedFilter=%7B%22sort%22%3A%22expiryDate%3Basc%22%2C%22date%22%3A%22"
    private const val ATOM_REST = "%22%2C%22tag%22%3A%5B%5D%2C%22product%22%3A%5B%5D%2C%22vintage%22%3A%5B%5D%2C%22office%22%3A%22%22%2C%22renewalType%22%3A%22upcoming%22%2C%22renewalSubType%22%3A%22defaults%22%7D&renewalType=upcoming&renewalSubType=defaults"

    val ALL: List<Portal> = listOf(
        Portal("ubportal", "NIC UB Portal", "Policies, renewals, registers", "https://niconline.co.in/ubportal/", color = 0xFF0B7A75.toInt(), insurer = "National Insurance", app = "com.genweb.nic.ubportal", steps = listOf("Quick Renewal", "Download Policy", "Download Policy Register", "Download MIS")),
        Portal("cd", "CD account recharge", "Pay into the CD account", "https://niconline.co.in/ubportal/", color = 0xFF00695C.toInt(), insurer = "National Insurance", steps = listOf("Menu", "CD Recharge")),
        Portal("pd", "PD account deposit", "Pay into the PD account", "https://nicportal.nic.co.in/nicportal/signin/login/corporate-agent", color = 0xFF283593.toInt(), insurer = "National Insurance"),
        Portal("inspection", "NIC Pre-Inspection", "8 photos of the vehicle in 20 minutes", app = "com.dmarketing.ub_inspection", color = 0xFF1B2A6B.toInt(), insurer = "National Insurance", steps = listOf("New Inspection", "Registration number", "8 photos", "Upload on the same day")),
        Portal(
            "atom", "Star Atom Pro", "Star Health: renewals and policies", "https://atompro.starhealth.in/sso/login",
            listOf(Shortcut("Renewals, next 7 days", ATOM_LIST + "next7Days" + ATOM_REST), Shortcut("Renewals, next 30 days", ATOM_LIST + "next30Days" + ATOM_REST)), 0xFF1565C0.toInt(), "Star Health", "com.atom3",
        ),
        Portal("star", "Star customer portal", "Star Health: page for customers", "https://customer.starhealth.in/sso/login", color = 0xFF0277BD.toInt(), insurer = "Star Health"),
        Portal("hitpa", "HITPA Partners", "Health claims of the government insurers", "https://partners.hitpa.co.in/login", color = 0xFFC62828.toInt(), app = "in.co.hitpa.partners"),
        Portal("parivahan", "mParivahan", "RC, licence, challan", "https://mparivahan.parivahan.gov.in/#/", color = 0xFFEF6C00.toInt(), app = "com.nic.mparivahan"),
        Portal("newindia", "New India Assurance", "Portal for agents and customers", "https://www.newindia.co.in/", color = 0xFFAD1457.toInt(), insurer = "New India Assurance"),
        Portal("lic", "My LIC", "Premiums and policies of LIC", app = "com.lic.customer.superapp", color = 0xFF1A237E.toInt(), insurer = "LIC"),
        Portal("licdigital", "LIC Digital", "App for LIC customers", app = "com.lic.liccustomer", color = 0xFFF9A825.toInt(), insurer = "LIC"),
        Portal("alertbox", "AlertBox", "Says aloud when money arrives", app = "com.alertbox.app", color = 0xFF6A1B9A.toInt()),
    )

    fun find(id: String): Portal? = ALL.firstOrNull { it.id == id }

    /** The portal that a page belongs to, so that its policies carry the name of the insurer. */
    fun of(address: String): Portal? = Hosts.of(address).let { host -> ALL.firstOrNull { host.isNotEmpty() && it.host == host } }
}
