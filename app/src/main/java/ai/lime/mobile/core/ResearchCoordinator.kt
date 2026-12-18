package ai.lime.mobile.core

/**
 * Coordinates retrieval -> draft -> claim/source mapping -> evidence gate.
 *
 * This is an orchestration boundary, not a search provider or a truth oracle.
 * Implementations of ClaimSupportAnalyzer must check whether each claim is
 * actually entailed by the cited excerpt; URL validity alone is insufficient.
 * The caller must show citations from [ResearchResponse.sources] with the answer.
 */
fun interface DraftAnswerGenerator {
    suspend fun draft(query: String, sources: List<EvidenceSource>): String
}

fun interface ClaimSupportAnalyzer {
    suspend fun analyze(
        draft: String,
        sources: List<EvidenceSource>
    ): List<SupportedClaim>
}

enum class ResearchStatus {
    VERIFIED_FOR_PRESENTATION,
    INSUFFICIENT_EVIDENCE,
    NO_SOURCES,
    EMPTY_DRAFT
}

data class ResearchResponse(
    val status: ResearchStatus,
    val answer: String?,
    val sources: List<EvidenceSource>,
    val assessment: EvidenceAssessment?
)

class ResearchCoordinator(
    private val collector: ParallelEvidenceCollector,
    private val generator: DraftAnswerGenerator,
    private val claimAnalyzer: ClaimSupportAnalyzer
) {
    suspend fun answer(
        query: String,
        requirement: EvidenceRequirement,
        nowEpochMillis: Long
    ): ResearchResponse {
        require(query.isNotBlank()) { "Research query cannot be blank" }

        val sources = collector.collect(query)
        if (sources.isEmpty()) {
            return ResearchResponse(
                ResearchStatus.NO_SOURCES, null, emptyList(), null
            )
        }

        val draft = generator.draft(query, sources).trim()
        if (draft.isEmpty()) {
            return ResearchResponse(
                ResearchStatus.EMPTY_DRAFT, null, sources, null
            )
        }

        val claims = claimAnalyzer.analyze(draft, sources)
        val assessment = EvidenceVerifier.assess(
            claims = claims,
            sources = sources,
            requirement = requirement,
            nowEpochMillis = nowEpochMillis
        )

        return if (assessment.sufficient) {
            ResearchResponse(
                ResearchStatus.VERIFIED_FOR_PRESENTATION,
                draft,
                assessment.acceptedSources,
                assessment
            )
        } else {
            // Do not expose an unsupported draft as a factual answer.
            ResearchResponse(
                ResearchStatus.INSUFFICIENT_EVIDENCE,
                null,
                assessment.acceptedSources,
                assessment
            )
        }
    }
}
