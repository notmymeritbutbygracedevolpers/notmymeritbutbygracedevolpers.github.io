package app.printnest.print.service.news

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import app.printnest.core.design.Guide
import app.printnest.core.design.NoticeCard
import app.printnest.core.design.NoticeText
import app.printnest.print.service.R
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.Typefaces
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What the app tells about when it is closed. Each kind has a switch of its own in the settings of the phone. */
enum class NoticeKind(internal val channel: String, @StringRes internal val title: Int, @StringRes internal val about: Int, internal val guide: Guide, internal val tint: Int) {
    POLICY("policies", R.string.channel_policies, R.string.channel_policies_about, Guide.ARRIVE, 0xFF0077B6.toInt()),
    CAMPUS("campus", R.string.channel_campus, R.string.channel_campus_about, Guide.DESK, 0xFF5F3DC4.toInt()),
    RENEWAL("renewals", R.string.channel_renewals, R.string.channel_renewals_about, Guide.RENEW, 0xFFC2255C.toInt()),
    MORNING("morning", R.string.channel_morning, R.string.channel_morning_about, Guide.REMIND, 0xFF0B7A75.toInt()),
    JOB("jobs", R.string.channel_jobs, R.string.channel_jobs_about, Guide.JOBS, 0xFF2B8A3E.toInt()),
}

/** A button below a notice. */
class NoticeButton(val title: String, val opens: PendingIntent)

/** Shows notices with a large picture and with buttons. */
@Singleton
class Notices @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    /** False when the user does not want any notices, or has not been asked yet. */
    val allowed: Boolean get() = manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** A newer notice with the same [tag] takes the place of the old one. */
    fun show(kind: NoticeKind, tag: String, text: NoticeText, opens: PendingIntent, buttons: List<NoticeButton> = emptyList(), guide: Guide = kind.guide) {
        if (!allowed) return
        val channel = NotificationChannel(kind.channel, context.getString(kind.title), NotificationManager.IMPORTANCE_HIGH).apply { description = context.getString(kind.about) }
        manager.createNotificationChannel(channel)
        val picture = picture(kind, text, guide)
        val builder = NotificationCompat.Builder(context, kind.channel).setSmallIcon(R.drawable.ic_notification).setColor(kind.tint).setContentTitle(text.title).setContentText((listOf(text.tag) + text.lines).filter { it.isNotBlank() }.joinToString(" \u00b7 "))
            .setContentIntent(opens).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setLargeIcon(badge(guide)).setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?).setSummaryText(text.lines.firstOrNull().orEmpty()))
        buttons.take(3).forEach { builder.addAction(0, it.title, it.opens) }
        try {
            manager.notify(tag, kind.ordinal, builder.build())
        } catch (_: SecurityException) {
            // The user has taken the permission back at this very moment.
        }
    }

    fun hide(kind: NoticeKind, tag: String) = manager.cancel(tag, kind.ordinal)

    private fun painter() = DesignPainter(Typefaces.of(context), PhotoShelf(context, { File(it) }, 1))

    private fun picture(kind: NoticeKind, text: NoticeText, guide: Guide): Bitmap {
        val faces = Typefaces.of(context)
        val pen = android.graphics.Paint().apply { textSize = MEASURE }
        val ops = NoticeCard { t, face -> pen.typeface = faces[face]; pen.measureText(t) / MEASURE }.draw(guide, text, kind.tint)
        return createBitmap(PICTURE, PICTURE / 2).also { painter().draw(Canvas(it), ops, PICTURE / NoticeCard.WIDTH) }
    }

    /** The guide alone, for the small form of the notice. */
    private fun badge(guide: Guide): Bitmap = createBitmap(BADGE, BADGE).also { b ->
        val canvas = Canvas(b)
        val scale = BADGE / Guide.WIDTH
        canvas.translate(0f, (BADGE - Guide.HEIGHT * scale) / 2)
        painter().draw(canvas, guide.draw(0.97f), scale)
    }

    private companion object {
        const val PICTURE = 1024
        const val BADGE = 256
        const val MEASURE = 100f
    }
}
