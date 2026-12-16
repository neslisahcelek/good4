package com.good4.community

/** Runs whose sticker this student already saw being won; stored on the device only, per account. */
expect fun loadSeenRunIds(userId: String): Set<String>

expect fun saveSeenRunIds(userId: String, ids: Set<String>)
