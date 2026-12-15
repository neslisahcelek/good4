package com.good4.community

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val EventLinkHosts = setOf("good4tr.com", "www.good4tr.com")
private val EventIdPattern = Regex("^[A-Za-z0-9_-]{1,128}$")

/**
 * Reads the event id from a community event share link, `https://good4tr.com/e/<eventId>`
 * (the page served by the eventSharePage function). Query and fragment are ignored; any other
 * host, path or id shape is rejected.
 */
internal fun parseEventShareLink(raw: String): String? {
    val link = raw.trim().substringBefore('#').substringBefore('?')
    val scheme = "https://"
    if (!link.startsWith(scheme, ignoreCase = true)) return null
    val rest = link.substring(scheme.length)
    val host = rest.substringBefore('/').lowercase()
    if (host !in EventLinkHosts) return null
    val segments = rest.substringAfter('/', "").trimEnd('/').split('/')
    if (segments.size != 2 || segments[0] != "e") return null
    return segments[1].takeIf { EventIdPattern.matches(it) }
}

/** The public page of an event, the inverse of [parseEventShareLink]. */
internal fun eventShareLink(eventId: String): String = "https://good4tr.com/e/$eventId"

/** The public page answers 404 for drafts, cancelled events and unlisted communities, so those are not shared. */
internal fun isEventShareable(community: CommunityDto, event: CommunityEntryDto): Boolean =
    event.kind == "event" && event.status == "published" && community.listed

/** Holds an event share link until navigation is ready (signed in, past splash/login) to open the event. */
object EventLinks {
    private val incoming = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = incoming.asStateFlow()

    /** Returns true when [url] was an event share link, so callers can skip other link handlers. */
    fun receive(url: String): Boolean {
        val eventId = parseEventShareLink(url) ?: return false
        incoming.value = eventId
        return true
    }

    fun consume(eventId: String) {
        if (incoming.value == eventId) incoming.value = null
    }
}
