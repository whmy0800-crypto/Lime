package ai.lime.mobile.core

import java.net.URI
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class SourceAuthority {
    OFFICIAL_PRIMARY,
    PEER_REVIEWED,
    REPUTABLE_SECONDARY,
    COMMUNITY,
    UNKNOWN
}

enum class EvidenceRequirement {
    BASIC,
    IMPORTANT,
    CURRENT
}

data class EvidenceSource(
    val id: String,
    val title: String,
    val url: String,
    val publisherId: String,
    val excerpt: String,
    val authority: SourceAuthority,
    val fetchedAtEpochMillis: Long,
    val publishedAtEpochMillis: Long? = null
)

data class SupportedClaim(
    val text: String,
    val sourceIds: Set<String>
)

data class EvidenceAssessment(
    val sufficient: Boolean,
    val acceptedSources: List<EvidenceSource>,
    val missingClaims: List<String>,
    val reason: String
)

/**
 * A source sufficiency gate, not a truth oracle. It checks traceability,
 * HTTPS, publisher independence and freshness before factual claims can
 * be presented as source-backed. Semantic entailment must also be checked
 * by the answer composer against each cited excerpt.
 */
object EvidenceVerifier {
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun assess(
        claims: List<SupportedClaim>,
        sources: List<EvidenceSource>,
        requirement: EvidenceRequirement,
        nowEpochMillis: Long
    ): EvidenceAssessment {
        if (claims.isEmpty()) {
            return EvidenceAssessment(false, emptyList(), emptyList(), "لا توجد ادعاءات محددة للتحقق منها.")
        }

        val safeSources = sources
            .filter(::isStructurallyValid)
            .distinctBy { normalizeUrl(it.url) }
            .filter { it.fetchedAtEpochMillis <= nowEpochMillis }
            .filter { isFresh(it, requirement, nowEpochMillis) }

        val acceptedIds = safeSources.map { it.id }.toSet()
        val missing = claims.filter { claim ->
            claim.text.isBlank() || claim.sourceIds.none { it in acceptedIds }
        }.map { it.text }

        val linkedSources = safeSources.filter { source ->
            claims.any { source.id in it.sourceIds }
        }
        val reliable = linkedSources.filter {
            it.authority == SourceAuthority.OFFICIAL_PRIMARY ||
                it.authority == SourceAuthority.PEER_REVIEWED ||
                it.authority == SourceAuthority.REPUTABLE_SECONDARY
        }
        val independentPublishers = reliable.map { it.publisherId.trim().lowercase() }
            .filter { it.isNotBlank() }.distinct().size

        val enoughIndependentSources = when (requirement) {
            EvidenceRequirement.BASIC ->
                reliable.any {
                    it.authority == SourceAuthority.OFFICIAL_PRIMARY ||
                        it.authority == SourceAuthority.PEER_REVIEWED
                } || independentPublishers >= 2
            EvidenceRequirement.IMPORTANT -> independentPublishers >= 2
            EvidenceRequirement.CURRENT ->
                reliable.any { it.authority == SourceAuthority.OFFICIAL_PRIMARY } &&
                    linkedSources.any { nowEpochMillis - it.fetchedAtEpochMillis <= 6L * 60L * 60L * 1000L }
        }

        val enoughClaimCoverage = missing.isEmpty()
        val sufficient = enoughClaimCoverage && enoughIndependentSources
        val reason = when {
            !enoughClaimCoverage -> "بعض الادعاءات لا تملك مصدراً صالحاً مرتبطاً بها."
            !enoughIndependentSources -> "الأدلة الحالية لا تحقق مستوى الاستقلالية أو الحداثة المطلوب."
            else -> "توجد مصادر صالحة ومستقلة مرتبطة بالادعاءات؛ يلزم فحص تطابق نص المصدر مع كل ادعاء قبل الجزم."
        }
        return EvidenceAssessment(sufficient, linkedSources, missing, reason)
    }

    private fun isStructurallyValid(source: EvidenceSource): Boolean {
        if (source.id.isBlank() || source.title.isBlank() || source.publisherId.isBlank() ||
            source.excerpt.isBlank() || source.url.isBlank()) return false
        return try {
            val uri = URI(source.url)
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null
        } catch (_: Exception) {
            false
        }
    }

    private fun isFresh(
        source: EvidenceSource,
        requirement: EvidenceRequirement,
        now: Long
    ): Boolean {
        val age = now - source.fetchedAtEpochMillis
        return when (requirement) {
            EvidenceRequirement.BASIC -> true
            EvidenceRequirement.IMPORTANT -> age <= 365L * DAY_MS
            EvidenceRequirement.CURRENT ->
                age <= 6L * 60L * 60L * 1000L &&
                    (source.publishedAtEpochMillis == null ||
                        now - source.publishedAtEpochMillis <= 30L * DAY_MS)
        }
    }

    private fun normalizeUrl(url: String): String =
        url.trim().removeSuffix("/").lowercase()
}

interface EvidenceSearchProvider {
    suspend fun search(query: String): List<EvidenceSource>
}

/** Runs independent providers concurrently and removes duplicate URLs. */
class ParallelEvidenceCollector(
    private val providers: List<EvidenceSearchProvider>
) {
    suspend fun collect(query: String): List<EvidenceSource> = coroutineScope {
        require(query.isNotBlank()) { "Search query cannot be blank" }
        providers.map { provider ->
            async { runCatching { provider.search(query) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten().distinctBy { it.url.trim().removeSuffix("/").lowercase() }
    }
}
