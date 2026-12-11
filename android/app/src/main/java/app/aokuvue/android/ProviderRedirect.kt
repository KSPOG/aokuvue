package app.aokuvue.android

import java.net.URI
import java.util.Locale

/** Explicit same-origin HTTPS redirects; never forward requests to an unverified domain. */
internal object ProviderRedirect {
    const val MAX_HOPS = 5
    fun validate(uri: URI, host: String): URI {
        require(uri.scheme.equals("https", true) &&
            uri.host?.lowercase(Locale.ROOT) == host.lowercase(Locale.ROOT) &&
            uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            uri.fragment == null) { "Unexpected provider origin" }
        return uri
    }
    fun next(current: URI, status: Int, location: String?, host: String, visited: Set<URI>): URI {
        require(status in setOf(301, 302, 303, 307, 308)) { "Unsupported redirect status" }
        require(visited.size <= MAX_HOPS) { "Provider redirect limit reached" }
        require(!location.isNullOrBlank()) { "Provider redirect missing Location" }
        val destination = validate(current.resolve(location).normalize(), host)
        require(destination !in visited) { "Provider redirect loop" }
        return destination
    }
}
