package app.printnest.hub.data

import app.printnest.core.hub.Clients
import app.printnest.core.hub.PaperKind
import app.printnest.render.share.PictureSupply
import app.printnest.render.share.SuppliedGroup
import app.printnest.render.share.SuppliedPicture
import java.io.IOException
import javax.inject.Inject

/** Offers the papers and photos of the clients in every place that needs a picture: photo pages, card copies, designs. */
class ClientSupply @Inject constructor(private val store: HubStore, private val files: HubFiles, private val sync: HubSync) : PictureSupply {
    override val label = "Papers of my clients"
    override val searchable = true

    override suspend fun find(words: String): List<SuppliedGroup> {
        val state = store.open()
        val clients = if (words.isBlank()) state.clients.sortedByDescending { it.changed } else Clients.search(words, state.clients, state.contracts)
        val papers = state.papers.filter { !it.file.endsWith(".pdf") && (it.file.isNotEmpty() || it.drive.isNotEmpty()) && it.kind != PaperKind.POLICY }.groupBy { it.client }
        return clients.asSequence().mapNotNull { c ->
            val photo = c.photo.takeIf { it.isNotEmpty() }?.let { name -> SuppliedPicture("photo ${c.id} $name", PaperKind.PHOTO.label, PaperKind.PHOTO.label, { files.picture(name, SMALL) }) { files.file(name)?.takeIf { it.exists() } } }
            val pictures = listOfNotNull(photo) + papers[c.id].orEmpty().map { p ->
                SuppliedPicture("paper ${p.id}", p.kind.label, p.kind.label, { files.picture(p.file, SMALL) }) {
                    // It can lie in Google Drive only, when another phone has added it.
                    try {
                        if (sync.fetch(p)) store.open().papers.firstOrNull { it.id == p.id }?.let { files.file(it.file) } else null
                    } catch (_: IOException) {
                        null
                    }
                }
            }
            if (pictures.isEmpty()) null else SuppliedGroup(c.name, pictures)
        }.take(MOST).toList()
    }

    private companion object {
        const val SMALL = 200
        const val MOST = 40
    }
}
