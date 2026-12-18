package af.kabulfood.app

/**
 * Kabul Food server configuration.
 *
 * Firebase project "Kabul Food" (nth-rookery-460817-u0), free Spark plan.
 * Values from Firebase Console → Project settings → Your apps:
 *   - FIREBASE_API_KEY   = "apiKey"
 *   - FIREBASE_PROJECT_ID = "projectId"
 *
 * These are public client identifiers (like Negin AAC); security is
 * enforced by Firestore Rules + Firebase Auth, not by hiding them.
 * Until they are filled in, the app shows an exact Dari error and
 * does not pretend to work.
 */
object FirebaseConfig {
    const val FIREBASE_API_KEY = "AIzaSyDYENs5ow14u0gDK-mXmpcz7UJlndWeTZg"
    const val FIREBASE_PROJECT_ID = "nth-rookery-460817-u0"

    /** The one and only admin account (confirmed by Qais, 2026-12-19). */
    const val ADMIN_EMAIL = "qhvisionx@gmail.com"

    val isConfigured: Boolean
        get() = !FIREBASE_API_KEY.startsWith("TODO") && !FIREBASE_PROJECT_ID.startsWith("TODO")
}
