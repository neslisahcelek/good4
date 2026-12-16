package com.good4.community

import platform.Foundation.NSUserDefaults

private fun key(userId: String) = "seen_run_ids_$userId"

actual fun loadSeenRunIds(userId: String): Set<String> =
    NSUserDefaults.standardUserDefaults.stringForKey(key(userId))?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()

actual fun saveSeenRunIds(userId: String, ids: Set<String>) {
    // Event ids never contain commas, so a joined string is enough.
    NSUserDefaults.standardUserDefaults.setObject(ids.joinToString(","), key(userId))
}
