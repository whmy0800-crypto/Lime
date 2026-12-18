package ai.lime.mobile.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ResearchCoordinatorTest {
    private val now = 1_800_000_000_000L

    private fun source(id: String, publisher: String) = EvidenceSource(
        id = id,
        title = "Official source",
        url = "https://$publisher.example/facts",
        publisherId = publisher,
        excerpt = "The cited excerpt supports the test claim.",
        authority = SourceAuthority.OFFICIAL_PRIMARY,
        fetchedAtEpochMillis = now - 60_000L
    )

    @Test fun doesNotGenerateWhenNoSourcesExist() = runBlocking {
        var generated = false
        val coordinator = ResearchCoordinator(
            ParallelEvidenceCollector(emptyList()),
            DraftAnswerGenerator { _, _ -> generated = true; "draft" },
            ClaimSupportAnalyzer { _, _ -> emptyList() }
        )

        val result = coordinator.answer("question", EvidenceRequirement.BASIC, now)

        assertEquals(ResearchStatus.NO_SOURCES, result.status)
        assertNull(result.answer)
        assertFalse(generated)
    }

    @Test fun withholdsDraftWhenClaimsHaveNoSupportingSource() = runBlocking {
        val provider = object : EvidenceSearchProvider {
            override suspend fun search(query: String) = listOf(source("s1", "gov"))
        }
        val coordinator = ResearchCoordinator(
            ParallelEvidenceCollector(listOf(provider)),
            DraftAnswerGenerator { _, _ -> "Unsupported statement" },
            ClaimSupportAnalyzer { _, _ ->
                listOf(SupportedClaim("Unsupported statement", emptySet()))
            }
        )

        val result = coordinator.answer("question", EvidenceRequirement.BASIC, now)

        assertEquals(ResearchStatus.INSUFFICIENT_EVIDENCE, result.status)
        assertNull(result.answer)
    }

    @Test fun returnsDraftOnlyAfterEvidenceGatePasses() = runBlocking {
        val provider = object : EvidenceSearchProvider {
            override suspend fun search(query: String) = listOf(source("s1", "gov"))
        }
        val coordinator = ResearchCoordinator(
            ParallelEvidenceCollector(listOf(provider)),
            DraftAnswerGenerator { _, _ -> "Supported statement" },
            ClaimSupportAnalyzer { _, _ ->
                listOf(SupportedClaim("Supported statement", setOf("s1")))
            }
        )

        val result = coordinator.answer("question", EvidenceRequirement.BASIC, now)

        assertEquals(ResearchStatus.VERIFIED_FOR_PRESENTATION, result.status)
        assertEquals("Supported statement", result.answer)
        assertEquals(listOf("s1"), result.sources.map { it.id })
    }

    @Test fun rejectsBlankResearchQuery() = runBlocking {
        val coordinator = ResearchCoordinator(
            ParallelEvidenceCollector(emptyList()),
            DraftAnswerGenerator { _, _ -> "draft" },
            ClaimSupportAnalyzer { _, _ -> emptyList() }
        )
        try {
            coordinator.answer("  ", EvidenceRequirement.BASIC, now)
            fail("Expected blank query to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
