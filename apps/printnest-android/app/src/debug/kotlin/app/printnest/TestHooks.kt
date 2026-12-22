package app.printnest

import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.PrinterGateway
import app.printnest.print.service.UsbCable
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentStore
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
}
