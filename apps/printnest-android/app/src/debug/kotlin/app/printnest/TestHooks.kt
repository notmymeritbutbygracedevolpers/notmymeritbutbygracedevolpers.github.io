package app.printnest

import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.Vault
import app.printnest.feature.widgets.Board
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.PrintRuns
import app.printnest.print.service.PrinterGateway
import app.printnest.print.service.ScannerGateway
import app.printnest.print.service.UsbCable
import app.printnest.print.service.news.Arrivals
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentStore
import app.printnest.render.PhoneFiles
import app.printnest.render.cover.CoverStore
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.design.DesignStore
import app.printnest.render.scan.ScanShelf
import app.printnest.render.share.Outbox
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets instrumented tests reach the real objects. Only part of debug builds. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TestHooks {
    fun gateway(): PrinterGateway
    fun manager(): PrintJobManager
    fun jobs(): JobRepository
    fun printers(): PrinterRepository
    fun importer(): DocumentImporter
    fun documents(): DocumentStore
    fun cable(): UsbCable
    fun designs(): DesignStore
    fun desk(): PolicyDesk
    fun covers(): CoverStore
    fun runs(): PrintRuns
    fun scanners(): ScannerGateway
    fun shelf(): ScanShelf
    fun outbox(): Outbox
    fun phone(): PhoneFiles
    fun recents(): RecentDao
    fun settings(): SettingsRepository
    fun vault(): Vault
    fun arrivals(): Arrivals
    fun boards(): Set<@JvmSuppressWildcards Board>
}
