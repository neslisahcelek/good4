package config

import com.good4.core.util.AppEnvironment
import com.good4.core.util.FirebaseBackend

/**
 * Central release switches for flows whose availability is not determined by
 * backend compatibility alone. Production and test apps currently both use V2.
 */
object ReleaseFeatures {
    private val isV2 get() = AppEnvironment.firebaseBackend == FirebaseBackend.V2

    /**
     * Askıda yemek is not offered (product decision, 04.12.2026): the shortcut stays hidden for every
     * account, campus-test accounts included. The V2 campaign screen is kept so it can come back.
     */
    val suspendedMeals: Boolean get() = false

    /** Local email/password login and registration UI; this does not control edu verification mail delivery. */
    val eduEmailAuth: Boolean get() = AppEnvironment.useFirebaseEmulators

    /**
     * Kampüs Dolabı is left out of the next release (product decision, 04.12.2026): every entry point
     * (home shortcut, login pills, push taps, edu link landing) is hidden. Screens and V2 market
     * callables are kept; set this back to `isV2` to bring it back.
     */
    val campusCloset: Boolean get() = false

    /**
     * Sosyal etkinlikler are left out of the next release (product decision, 04.12.2026), hidden the
     * same way as Kampüs Dolabı. Set this back to `isV2` to bring them back; the server still gates
     * them through app_config.
     */
    val socialActivities: Boolean get() = false

    /** Kampüs etkinlikleri read the imported `campusEvents` collection, which exists only on V2 projects. */
    val campusEvents: Boolean get() = isV2

    /** Kampüs Kedileri call V2 Cloud Functions (`campusCats.ts`). */
    val campusCats: Boolean get() = isV2

    /** In-app staff panels still use legacy collections; V2 staff are sent to the web panel. */
    val inAppStaffPanels: Boolean get() = !isV2

    val WEB_PANEL_URL: String get() = if (AppEnvironment.useFirebaseEmulators) "http://${AppEnvironment.firebaseEmulatorHost}:5005/admin" else "https://${AppEnvironment.firebaseProjectId}.web.app/admin"
    /** The web form a club fills in to join Good4; an admin approves it and makes the applicant the manager. */
    val COMMUNITY_APPLY_URL: String get() = if (AppEnvironment.useFirebaseEmulators) "http://${AppEnvironment.firebaseEmulatorHost}:5005/topluluk-basvuru" else "https://${AppEnvironment.firebaseProjectId}.web.app/topluluk-basvuru"
    val COMMUNITY_PANEL_URL: String get() = if (AppEnvironment.useFirebaseEmulators) "http://${AppEnvironment.firebaseEmulatorHost}:5005/topluluk-paneli" else "https://${AppEnvironment.firebaseProjectId}.web.app/topluluk-paneli"
}
