package com.example.custom.core.plugin

/**
 * What a scheduled feature should do to converge its persisted session state
 * with the current time window. Computed by pure functions so the decision
 * can be unit-tested without Android.
 */
enum class ReconcileAction {
    /** Window is active and no session is running: enter the mode. */
    ENTER,

    /** Window and session are both active: re-apply device settings
     *  (e.g. after reboot) without overwriting the restore snapshot. */
    REAPPLY,

    /** Session is running but should not be: exit and restore settings. */
    EXIT,

    /** Persisted state already matches the window. */
    NONE
}
