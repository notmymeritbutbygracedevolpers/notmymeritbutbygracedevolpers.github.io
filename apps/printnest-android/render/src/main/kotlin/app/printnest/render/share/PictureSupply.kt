package app.printnest.render.share

import android.graphics.Bitmap
import app.printnest.render.scan.ScanShelf
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** One picture that lies in the app already. [role] says what it shows, in the words of the layouts, for example "PAN card". */
class SuppliedPicture(val key: String, val label: String, val role: String, val small: suspend () -> Bitmap?, val file: suspend () -> File?)

class SuppliedGroup(val title: String, val pictures: List<SuppliedPicture>)

/** A part of the app that has pictures to offer wherever one is needed: the scanned pages, or the papers of clients. */
interface PictureSupply {
    val label: String

    /** Whether there can be so many groups that a search helps. */
    val searchable: Boolean
    suspend fun find(words: String): List<SuppliedGroup>
}

/** The pages that wait in the scanner. */
class ScanSupply @Inject constructor(private val shelf: ScanShelf) : PictureSupply {
    override val label = "Scanned pages"
    override val searchable = false

    override suspend fun find(words: String): List<SuppliedGroup> {
        val pages = shelf.open().pages
        return if (pages.isEmpty()) emptyList() else listOf(SuppliedGroup("", pages.mapIndexed { i, page -> SuppliedPicture(page.id, "Page ${i + 1}", "", { withContext(Dispatchers.Default) { shelf.develop(page, SMALL) } }, { shelf.flat(page) }) }))
    }

    private companion object {
        const val SMALL = 90_000
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SupplyModule {
    @Multibinds abstract fun supplies(): Set<PictureSupply>
    @Binds @IntoSet abstract fun scans(supply: ScanSupply): PictureSupply
}
