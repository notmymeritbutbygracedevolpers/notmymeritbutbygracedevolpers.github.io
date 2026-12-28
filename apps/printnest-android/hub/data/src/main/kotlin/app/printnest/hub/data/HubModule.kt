package app.printnest.hub.data

import app.printnest.print.service.news.OnWake
import app.printnest.render.cover.PolicyListener
import app.printnest.render.share.PictureSupply
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class HubModule {
    @Binds @IntoSet abstract fun book(book: PolicyBook): PolicyListener
    @Binds @IntoSet abstract fun reminders(reminders: HubReminders): OnWake
    @Binds @IntoSet abstract fun sync(sync: HubSync): OnWake
    @Binds @IntoSet abstract fun supply(supply: ClientSupply): PictureSupply
}
