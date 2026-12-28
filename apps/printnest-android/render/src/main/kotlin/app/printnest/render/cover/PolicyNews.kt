package app.printnest.render.cover

import app.printnest.core.policy.Policy
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Inject
import javax.inject.Singleton

/** What has been done with a policy on this phone. */
enum class PolicyStep { ARRIVED, PRINTED, SENT, COVERED }

/** A part of the app that keeps books about policies. PrintNest itself has none. The insurance hub has. */
fun interface PolicyListener {
    /** [document] is the number of the PDF in the app. */
    suspend fun happened(step: PolicyStep, policy: Policy, document: String)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PolicyListenerModule {
    @Multibinds abstract fun all(): Set<PolicyListener>
}

/** Tells everybody who wants to know. */
@Singleton
class PolicyNews @Inject constructor(private val listeners: Set<@JvmSuppressWildcards PolicyListener>) {
    suspend fun tell(step: PolicyStep, policy: Policy, document: String) = listeners.forEach { it.happened(step, policy, document) }
}
