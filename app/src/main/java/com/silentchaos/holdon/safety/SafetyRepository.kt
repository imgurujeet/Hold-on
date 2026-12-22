package com.silentchaos.holdon.safety

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.safetyDataStore by preferencesDataStore(name = "safety_prefs")

/**
 * Smart Safety's own DataStore. Separate from `auto_prefs` and `schedule_prefs`
 * on purpose — see [SafetySettings].
 */
class SafetyRepository(context: Context) {

    private val store = context.applicationContext.safetyDataStore

    companion object {
        /** At most this many trusted contacts. The spec asks for one or two. */
        const val MAX_CONTACTS = 2

        /** The history is for the user, not forensics: keep it bounded. */
        const val MAX_EVENTS = 100

        /** Enough for home, work and one more. A long list is a map, not a setting. */
        const val MAX_SAFE_PLACES = 5

        /** A few countries' worth of cached lookups is plenty for one trip. */
        const val MAX_LOOKUPS = 5

        private val MASTER = booleanPreferencesKey("master_enabled")
        private val SETUP_DONE = booleanPreferencesKey("setup_complete")
        private val DISPLAY_NAME = stringPreferencesKey("display_name")
        private val KEEP_ALIVE = booleanPreferencesKey("keep_alive")

        private val TIMEOUT = intPreferencesKey("check_in_timeout_minutes")
        private val ESCALATION = booleanPreferencesKey("escalation_enabled")
        private val SHARE_LOCATION = booleanPreferencesKey("share_location_in_alerts")

        /** Last time monitoring actually did something. Protection Health reads it. */
        private val LAST_ACTIVITY = longPreferencesKey("last_activity_at")

        // Serialized lists. The schedule module stores its windows the same way;
        // see docs/SMART_SAFETY.md for why this isn't Room yet.
        private val CONTACTS = stringPreferencesKey("trusted_contacts")
        private val EVENTS = stringPreferencesKey("safety_events")
        private val SESSION = stringPreferencesKey("check_in_session")
        private val SAFE_PLACES = stringPreferencesKey("safe_places")

        /** The one journey being watched, if any. */
        private val JOURNEY = stringPreferencesKey("journey")

        /** Ways you usually walk, learned from walks that ended in arriving. */
        private val SAVED_ROUTES = stringPreferencesKey("saved_routes")

        private val GUARDIAN = booleanPreferencesKey("guardian_enabled")
        private val GUARDIAN_START = intPreferencesKey("guardian_start_minutes")
        private val GUARDIAN_END = intPreferencesKey("guardian_end_minutes")
        private val GUARDIAN_INTERVAL = intPreferencesKey("guardian_interval_minutes")
        private val JOURNEY_MINUTES = intPreferencesKey("journey_default_minutes")
        private val EMERGENCY_CARD = booleanPreferencesKey("emergency_card_enabled")

        /** An alert composed but not yet carried off the phone. */
        private val PENDING_ALERT = stringPreferencesKey("pending_alert")
        private val LOOKED_UP_HELPLINES = stringPreferencesKey("looked_up_helplines")

        /** When Night Guardian last raised a check-in, so it can space them out. */
        private val GUARDIAN_LAST_ASK = longPreferencesKey("guardian_last_ask_at")

        /** How many of its questions were answered since last being somewhere safe. */
        private val GUARDIAN_STREAK = intPreferencesKey("guardian_answered_streak")

        /** Set by "Not tonight". Never outlives the night it was asked for. */
        private val GUARDIAN_MUTED_UNTIL = longPreferencesKey("guardian_muted_until")
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun Preferences.read(): SafetySettings {
        val d = SafetySettings()
        return SafetySettings(
            masterEnabled = this[MASTER] ?: d.masterEnabled,
            setupComplete = this[SETUP_DONE] ?: d.setupComplete,
            displayName = this[DISPLAY_NAME] ?: d.displayName,
            keepAliveRequested = this[KEEP_ALIVE] ?: d.keepAliveRequested,
            checkInTimeoutMinutes = this[TIMEOUT] ?: d.checkInTimeoutMinutes,
            guardianEnabled = this[GUARDIAN] ?: d.guardianEnabled,
            guardianStartMinutes = this[GUARDIAN_START] ?: d.guardianStartMinutes,
            guardianEndMinutes = this[GUARDIAN_END] ?: d.guardianEndMinutes,
            guardianIntervalMinutes = this[GUARDIAN_INTERVAL] ?: d.guardianIntervalMinutes,
            journeyDefaultMinutes = this[JOURNEY_MINUTES] ?: d.journeyDefaultMinutes,
            emergencyCardEnabled = this[EMERGENCY_CARD] ?: d.emergencyCardEnabled,
            escalationEnabled = this[ESCALATION] ?: d.escalationEnabled,
            shareLocationInAlerts = this[SHARE_LOCATION] ?: d.shareLocationInAlerts
        )
    }

    private fun Preferences.readContacts(): List<TrustedContact> =
        this[CONTACTS]?.let { raw ->
            runCatching { json.decodeFromString<List<TrustedContact>>(raw) }.getOrNull()
        } ?: emptyList()

    private fun Preferences.readEvents(): List<SafetyEvent> =
        this[EVENTS]?.let { raw ->
            runCatching { json.decodeFromString<List<SafetyEvent>>(raw) }.getOrNull()
        } ?: emptyList()

    private fun Preferences.readSession(): CheckInSession? =
        this[SESSION]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<CheckInSession>(raw) }.getOrNull()
        }

    private fun Preferences.readSafePlaces(): List<SafePlace> =
        this[SAFE_PLACES]?.let { raw ->
            runCatching { json.decodeFromString<List<SafePlace>>(raw) }.getOrNull()
        } ?: emptyList()

    val settings: Flow<SafetySettings> = store.data.map { it.read() }

    val safePlaces: Flow<List<SafePlace>> = store.data.map { it.readSafePlaces() }

    suspend fun currentSafePlaces(): List<SafePlace> = safePlaces.first()

    suspend fun saveSafePlace(place: SafePlace) {
        store.edit { prefs ->
            val existing = prefs.readSafePlaces().filterNot { it.id == place.id }
            if (existing.size >= MAX_SAFE_PLACES) return@edit
            prefs[SAFE_PLACES] = json.encodeToString(existing + place)
        }
    }

    suspend fun removeSafePlace(id: String) {
        store.edit { prefs ->
            prefs[SAFE_PLACES] = json.encodeToString(
                prefs.readSafePlaces().filterNot { it.id == id }
            )
        }
    }

    val guardianLastAskAt: Flow<Long> = store.data.map { it[GUARDIAN_LAST_ASK] ?: 0L }

    suspend fun currentGuardianLastAsk(): Long = guardianLastAskAt.first()

    suspend fun markGuardianAsked(at: Long = System.currentTimeMillis()) {
        store.edit { it[GUARDIAN_LAST_ASK] = at }
    }

    private fun Preferences.readJourney(): Journey? =
        this[JOURNEY]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<Journey>(raw) }.getOrNull()
        }

    val journey: Flow<Journey?> = store.data.map { it.readJourney() }

    suspend fun currentJourney(): Journey? = journey.first()

    /**
     * Reads the journey, applies [transform] and writes it back in one edit, so
     * an arrival and a due alarm can't both decide its fate.
     */
    suspend fun updateJourney(transform: (Journey?) -> Journey?): Journey? {
        var result: Journey? = null
        store.edit { p ->
            result = transform(p.readJourney())
            p[JOURNEY] = result?.let { json.encodeToString(it) } ?: ""
        }
        return result
    }

    private fun Preferences.readPendingAlert(): PendingAlert? =
        this[PENDING_ALERT]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<PendingAlert>(raw) }.getOrNull()
        }

    val pendingAlert: Flow<PendingAlert?> = store.data.map { it.readPendingAlert() }

    suspend fun currentPendingAlert(): PendingAlert? = pendingAlert.first()

    suspend fun savePendingAlert(alert: PendingAlert?) {
        store.edit { p ->
            p[PENDING_ALERT] = alert?.let { json.encodeToString(it) } ?: ""
        }
    }

    suspend fun markAlertHandedOff(at: Long = System.currentTimeMillis()) {
        store.edit { p ->
            val existing = p.readPendingAlert() ?: return@edit
            p[PENDING_ALERT] = json.encodeToString(existing.copy(handedOffAt = at))
        }
    }

    // Helpline lookups for countries HoldOn doesn't carry. Cached so the
    // screen still answers on the flight home with no signal, and kept out of
    // SafetySettings because it is downloaded data, not a setting of theirs.
    private fun Preferences.readLookups(): List<HelplineLookup.Result> =
        this[LOOKED_UP_HELPLINES]?.let { raw ->
            runCatching {
                json.decodeFromString<List<HelplineLookup.Result>>(raw)
            }.getOrNull()
        } ?: emptyList()

    val lookedUpHelplines: Flow<List<HelplineLookup.Result>> =
        store.data.map { it.readLookups() }

    suspend fun helplineLookupFor(iso: String): HelplineLookup.Result? =
        lookedUpHelplines.first().firstOrNull { it.iso.equals(iso, ignoreCase = true) }

    suspend fun saveHelplineLookup(result: HelplineLookup.Result) {
        store.edit { prefs ->
            val others = prefs.readLookups()
                .filterNot { it.iso.equals(result.iso, ignoreCase = true) }
                .takeLast(MAX_LOOKUPS - 1)
            prefs[LOOKED_UP_HELPLINES] = json.encodeToString(others + result)
        }
    }

    private fun Preferences.readRoutes(): List<SavedRoute> =
        this[SAVED_ROUTES]?.let { raw ->
            runCatching { json.decodeFromString<List<SavedRoute>>(raw) }.getOrNull()
        } ?: emptyList()

    val savedRoutes: Flow<List<SavedRoute>> = store.data.map { it.readRoutes() }

    suspend fun currentSavedRoutes(): List<SavedRoute> = savedRoutes.first()

    suspend fun routeFor(destinationPlaceId: String): SavedRoute? =
        currentSavedRoutes().firstOrNull {
            it.destinationPlaceId == destinationPlaceId && it.isUsable
        }

    /** Every learned way to one place, most walked first. */
    suspend fun routesTo(destinationPlaceId: String): List<SavedRoute> =
        currentSavedRoutes()
            .filter { it.destinationPlaceId == destinationPlaceId && it.isUsable }
            .sortedByDescending { it.walks }

    /**
     * Learn a walk.
     *
     * A walk down a way already known strengthens it rather than replacing
     * it — that is what makes `walks` mean anything. A walk down a different
     * way is kept beside it, because "the long way round that's lit" and "the
     * shortcut that isn't" are the two things worth comparing at 11pm.
     */
    suspend fun saveRoute(route: SavedRoute) {
        store.edit { prefs ->
            val all = prefs.readRoutes()
            val here = all.filter { it.destinationPlaceId == route.destinationPlaceId }
            val elsewhere = all.filterNot { it.destinationPlaceId == route.destinationPlaceId }

            val same = here.firstOrNull { RouteMemory.isSameWay(it.points, route.points) }

            val forHere = if (same != null) {
                // Same way again: keep the fresher trail, and count the walk.
                here.map {
                    if (it.id == same.id) {
                        route.copy(id = same.id, walks = same.walks + 1)
                    } else {
                        it
                    }
                }
            } else {
                // A different way. Make room by dropping the least walked.
                (here + route)
                    .sortedByDescending { it.walks }
                    .take(RouteMemory.MAX_VARIANTS_PER_DESTINATION)
            }

            prefs[SAVED_ROUTES] = json.encodeToString(
                (elsewhere + forHere).takeLast(RouteMemory.MAX_ROUTES * 2)
            )
        }
    }

    suspend fun forgetRoute(destinationPlaceId: String) {
        store.edit { prefs ->
            prefs[SAVED_ROUTES] = json.encodeToString(
                prefs.readRoutes().filterNot { it.destinationPlaceId == destinationPlaceId }
            )
        }
    }

    val guardianStreak: Flow<Int> = store.data.map { it[GUARDIAN_STREAK] ?: 0 }

    suspend fun currentGuardianStreak(): Int = guardianStreak.first()

    /** One more answered question, so the next one waits longer. */
    suspend fun bumpGuardianStreak() {
        store.edit { it[GUARDIAN_STREAK] = (it[GUARDIAN_STREAK] ?: 0) + 1 }
    }

    /** Called on reaching somewhere safe: the quiet owed goes back to normal. */
    suspend fun resetGuardianStreak() {
        store.edit { if ((it[GUARDIAN_STREAK] ?: 0) != 0) it[GUARDIAN_STREAK] = 0 }
    }

    val guardianMutedUntil: Flow<Long> = store.data.map { it[GUARDIAN_MUTED_UNTIL] ?: 0L }

    suspend fun currentGuardianMutedUntil(): Long = guardianMutedUntil.first()

    suspend fun muteGuardianUntil(at: Long) {
        store.edit { it[GUARDIAN_MUTED_UNTIL] = at }
    }

    val lastActivityAt: Flow<Long> = store.data.map { it[LAST_ACTIVITY] ?: 0L }

    suspend fun current(): SafetySettings = settings.first()

    suspend fun currentLastActivity(): Long = lastActivityAt.first()

    suspend fun update(transform: (SafetySettings) -> SafetySettings) {
        store.edit { p ->
            val n = transform(p.read())
            p[MASTER] = n.masterEnabled
            p[SETUP_DONE] = n.setupComplete
            p[DISPLAY_NAME] = n.displayName
            p[KEEP_ALIVE] = n.keepAliveRequested
            p[TIMEOUT] = n.checkInTimeoutMinutes
            p[ESCALATION] = n.escalationEnabled
            p[SHARE_LOCATION] = n.shareLocationInAlerts
            p[GUARDIAN] = n.guardianEnabled
            p[GUARDIAN_START] = n.guardianStartMinutes
            p[GUARDIAN_END] = n.guardianEndMinutes
            p[GUARDIAN_INTERVAL] = n.guardianIntervalMinutes
            p[JOURNEY_MINUTES] = n.journeyDefaultMinutes
            p[EMERGENCY_CARD] = n.emergencyCardEnabled
        }
    }

    // ------------------------------------------------------------------
    // Trusted contacts
    // ------------------------------------------------------------------

    val contacts: Flow<List<TrustedContact>> = store.data.map { it.readContacts() }

    suspend fun currentContacts(): List<TrustedContact> = contacts.first()

    /** Adds or replaces by id. Silently ignored once [MAX_CONTACTS] is reached. */
    suspend fun saveContact(contact: TrustedContact) {
        store.edit { p ->
            val existing = p.readContacts()
            val updated = if (existing.any { it.id == contact.id }) {
                existing.map { if (it.id == contact.id) contact else it }
            } else {
                if (existing.size >= MAX_CONTACTS) return@edit
                existing + contact
            }
            p[CONTACTS] = json.encodeToString(updated)
        }
    }

    suspend fun removeContact(id: String) {
        store.edit { p ->
            p[CONTACTS] = json.encodeToString(p.readContacts().filterNot { it.id == id })
        }
    }

    // ------------------------------------------------------------------
    // Safety history
    // ------------------------------------------------------------------

    val events: Flow<List<SafetyEvent>> = store.data.map { it.readEvents() }

    suspend fun currentEvents(): List<SafetyEvent> = events.first()

    /** Newest first, capped at [MAX_EVENTS]. */
    suspend fun addEvent(event: SafetyEvent) {
        store.edit { p ->
            val updated = (listOf(event) + p.readEvents()).take(MAX_EVENTS)
            p[EVENTS] = json.encodeToString(updated)
        }
    }

    suspend fun clearEvents() {
        store.edit { it[EVENTS] = json.encodeToString(emptyList<SafetyEvent>()) }
    }

    // ------------------------------------------------------------------
    // The live check-in
    // ------------------------------------------------------------------

    val session: Flow<CheckInSession?> = store.data.map { it.readSession() }

    suspend fun currentSession(): CheckInSession? = session.first()

    suspend fun saveSession(session: CheckInSession?) {
        store.edit { p ->
            if (session == null) p[SESSION] = "" else p[SESSION] = json.encodeToString(session)
        }
    }

    /**
     * Reads the session, applies [transform], and writes it back in one edit, so
     * a notification action and a timeout alarm can't both decide the fate of
     * the same check-in. Returns what was stored, or null if [transform] declined.
     */
    suspend fun updateSession(
        transform: (CheckInSession?) -> CheckInSession?
    ): CheckInSession? {
        var result: CheckInSession? = null
        store.edit { p ->
            result = transform(p.readSession())
            p[SESSION] = result?.let { json.encodeToString(it) } ?: ""
        }
        return result
    }

    suspend fun markActivity(at: Long = System.currentTimeMillis()) {
        store.edit { it[LAST_ACTIVITY] = at }
    }
}
