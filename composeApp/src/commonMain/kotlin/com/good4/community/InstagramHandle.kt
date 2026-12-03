package com.good4.community

/**
 * Communities type their Instagram any way they like: "@kulup", "kulup" or a pasted profile link.
 * We keep only the username, so the page can show "@kulup" and open the same profile everywhere.
 */
object InstagramHandle {
    private val username = Regex("^[a-z0-9._]{1,30}$")
    private val linkPrefix = Regex("^(?:https?://)?(?:www\\.|m\\.)?(?:instagram\\.com|instagr\\.am)/", RegexOption.IGNORE_CASE)

    /** The bare username, "" for a blank field (no Instagram), or null when it can't be a username. */
    fun normalize(input: String): String? {
        var value = input.trim()
        if (value.isEmpty()) return ""
        if (linkPrefix.containsMatchIn(value)) {
            value = value.replace(linkPrefix, "").substringBefore('?').substringBefore('#').trimEnd('/')
            if ('/' in value) return null
        }
        value = value.removePrefix("@").lowercase()
        if (!username.matches(value)) return null
        if (value.startsWith('.') || value.endsWith('.') || ".." in value) return null
        return value
    }

    fun profileUrl(handle: String): String = "https://instagram.com/$handle"
}
