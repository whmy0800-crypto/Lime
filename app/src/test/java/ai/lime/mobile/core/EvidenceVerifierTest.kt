package ai.lime.mobile.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class EvidenceVerifierTest {
    private val now = 1_800_000_000_000L

    private fun source(
        id: String,
        publisher: String,
        authority: SourceAuthority = SourceAuthority.REPUTABLE_SECONDARY,
        fetched: Long = now - 60_000L,
        url: String = "https://$publisher.example/article"
    ) = EvidenceSource(
        id = id,
        title = "Source $id",
        url = url,
        publisherId = publisher,
        excerpt = "Evidence excerpt for claim",
        authority = authority,
        fetchedAtEpochMillis = fetched
    )

    @Test fun rejectsClaimsWithoutCitations() {
        val claim = SupportedClaim("Claim", emptySet())
        val result = EvidenceVerifier.assess(
            listOf(claim),
            listOf(source("s1", "news")),
            EvidenceRequirement.BASIC,
            now
        )
        assertFalse(result.sufficient)
        assertEquals(listOf("Claim"), result.missingClaims)
    }

    @Test fun basicAcceptsOnePrimarySourceWithClaimLink() {
        val s = source("s1", "official", SourceAuthority.OFFICIAL_PRIMARY)
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Claim", setOf("s1"))),
            listOf(s),
            EvidenceRequirement.BASIC,
            now
        )
        assertTrue(result.sufficient)
    }

    @Test fun importantRequiresIndependentPublishers() {
        val a = source("a", "publisher-a")
        val b = source("b", "publisher-b")
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Claim", setOf("a", "b"))),
            listOf(a, b),
            EvidenceRequirement.IMPORTANT,
            now
        )
        assertTrue(result.sufficient)
    }

    @Test fun importantRejectsSamePublisherTwice() {
        val a = source("a", "publisher-a", url = "https://publisher-a.example/one")
        val b = source("b", "publisher-a", url = "https://publisher-a.example/two")
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Claim", setOf("a", "b"))),
            listOf(a, b),
            EvidenceRequirement.IMPORTANT,
            now
        )
        assertFalse(result.sufficient)
    }

    @Test fun rejectsNonHttpsSources() {
        val unsafe = source("s1", "news").copy(url = "http://news.example/article")
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Claim", setOf("s1"))),
            listOf(unsafe),
            EvidenceRequirement.BASIC,
            now
        )
        assertFalse(result.sufficient)
    }

    @Test fun currentRequiresRecentOfficialPrimary() {
        val old = source("s1", "official", SourceAuthority.OFFICIAL_PRIMARY, now - 8L * 60L * 60L * 1000L)
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Current status", setOf("s1"))),
            listOf(old),
            EvidenceRequirement.CURRENT,
            now
        )
        assertFalse(result.sufficient)
    }

    @Test fun currentAcceptsFreshOfficialPrimary() {
        val fresh = source("s1", "official", SourceAuthority.OFFICIAL_PRIMARY)
        val result = EvidenceVerifier.assess(
            listOf(SupportedClaim("Current status", setOf("s1"))),
            listOf(fresh),
            EvidenceRequirement.CURRENT,
            now
        )
        assertTrue(result.sufficient)
    }

    @Test fun parallelCollectorContinuesWhenOneProviderFails() = runBlocking {
        val good = object : EvidenceSearchProvider {
            override suspend fun search(query: String) = listOf(source("a", "good"))
        }
        val bad = object : EvidenceSearchProvider {
            override suspend fun search(query: String): List<EvidenceSource> {
                error("provider unavailable")
            }
        }
        val results = ParallelEvidenceCollector(listOf(good, bad)).collect("test")
        assertEquals(1, results.size)
        assertEquals("a", results.first().id)
    }
}
