package com.good4.community

import android.content.Context
import org.koin.core.context.GlobalContext

private fun preferences() = GlobalContext.get().get<Context>().getSharedPreferences("good4_preferences", Context.MODE_PRIVATE)
private fun key(userId: String) = "seen_run_ids_$userId"

actual fun loadSeenRunIds(userId: String): Set<String> =
    runCatching { preferences().getStringSet(key(userId), emptySet()).orEmpty().toSet() }.getOrDefault(emptySet())

actual fun saveSeenRunIds(userId: String, ids: Set<String>) {
    runCatching { preferences().edit().putStringSet(key(userId), ids).apply() }
}
