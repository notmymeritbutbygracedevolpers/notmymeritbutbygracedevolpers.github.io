package app.printnest

import app.printnest.hub.data.HubFiles
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.HubReminders
import app.printnest.hub.data.HubStore
import app.printnest.hub.data.HubSync
import app.printnest.hub.data.Logins
import app.printnest.print.service.Handover
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets the tests of the hub reach its real objects. Only part of debug builds. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HubHooks {
    fun store(): HubStore
    fun files(): HubFiles
    fun prefs(): HubPrefs
    fun sync(): HubSync
    fun logins(): Logins
    fun reminders(): HubReminders
    fun handover(): Handover
}
