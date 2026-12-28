package app.printnest

import android.app.Application
import app.printnest.core.data.CrashNote
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.UsbCable
import app.printnest.print.service.news.Morning
import app.printnest.render.PdfOutput
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PrintNestApp : Application() {
    @Inject lateinit var jobs: PrintJobManager
    @Inject lateinit var cable: UsbCable
    @Inject lateinit var morning: Morning

    override fun onCreate() {
        super.onCreate()
        CrashNote.watch(this, BuildConfig.VERSION_NAME)
        PdfOutput.init(this)
        jobs.recover()
        cable.follow()
        morning.call()
        Shortcuts.set(this, Edition.SHORTCUTS)
    }
}
