package com.good4.core.util

import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import kotlin.experimental.ExperimentalNativeApi

@OptIn(ExperimentalNativeApi::class)
actual object AppEnvironment {
    actual val isEmailVerificationRequired: Boolean
        get() = firebaseBackend == FirebaseBackend.V2

    actual val isDebug: Boolean
        get() = Platform.isDebugBinary

    actual val useFirebaseEmulators: Boolean
        get() = isDebug && NSProcessInfo.processInfo.environment["USE_FIREBASE_EMULATORS"] == "true"
    actual val firebaseEmulatorHost: String get() = "127.0.0.1"
    actual val firebaseProjectId: String
        get() = if (useFirebaseEmulators) "demo-good4-v2" else when (NSBundle.mainBundle.bundleIdentifier) {
            "com.good4.iosApp", "com.good4.iosApp.v2" -> "good4tr-v2"
            "com.good4.iosApp.test" -> "good4tr-test"
            // A developer's own signing needs its own bundle id (com.good4.iosApp.test.<name>); it uses the test project.
            else -> if (NSBundle.mainBundle.bundleIdentifier.orEmpty().startsWith("com.good4.iosApp.test.")) "good4tr-test" else error("Unsupported application bundle: ${NSBundle.mainBundle.bundleIdentifier}")
        }

    actual val firebaseBackend: FirebaseBackend
        get() = when (firebaseProjectId) {
            "good4tr-v2", "good4tr-test", "demo-good4-v2" -> FirebaseBackend.V2
            else -> error("Unsupported Firebase project: $firebaseProjectId")
        }
}
