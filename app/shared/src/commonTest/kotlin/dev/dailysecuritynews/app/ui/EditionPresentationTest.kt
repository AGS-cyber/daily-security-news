package dev.dailysecuritynews.app.ui

import dev.dailysecuritynews.app.data.CisaKevProvenance
import dev.dailysecuritynews.app.data.CollectionSource
import dev.dailysecuritynews.app.data.CvssMetric
import dev.dailysecuritynews.app.data.DigestEdition
import dev.dailysecuritynews.app.data.EditionStats
import dev.dailysecuritynews.app.data.Item
import dev.dailysecuritynews.app.data.KevEnrichment
import dev.dailysecuritynews.app.data.NvdEnrichment
import dev.dailysecuritynews.app.data.NvdProvenance
import dev.dailysecuritynews.app.data.VulnerabilityIntelligence
import dev.dailysecuritynews.app.data.VulnerabilityProvenance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditionPresentationTest {

    private fun stats(configured: Int = 12, ok: Int = 12) = EditionStats(
        sourcesConfigured = configured,
        sourcesOk = ok,
        collected = 50,
        normalized = 50,
        deduped = 45,
        published = 10,
    )

    private fun digest(
        collection: List<CollectionSource>? = null,
        stats: EditionStats = stats(),
    ) = DigestEdition(
        date = "2026-12-25",
        generatedAt = "2026-12-25T18:14:09.683Z",
        degraded = emptyList(),
        collection = collection,
        stats = stats,
        items = emptyList(),
    )

    private fun storyWithCves(vararg cves: VulnerabilityIntelligence) = Item(
        id = "s1",
        sourceId = "bleepingcomputer",
        sourceKind = "rss",
        title = "Story",
        url = "https://example.com/story",
        canonicalUrl = "https://example.com/story",
        publishedAt = "2026-12-25T10:00:00.000Z",
        alsoCoveredBy = emptyList(),
        cves = cves.toList(),
    )

    // --- source name mapping -----------------------------------------------

    @Test
    fun configuredSourceIdsMapToHumanReadableNames() {
        val expected = mapOf(
            "krebs" to "Krebs on Security",
            "bleepingcomputer" to "BleepingComputer",
            "thehackernews" to "The Hacker News",
            "therecord" to "The Record",
            "securityweek" to "SecurityWeek",
            "darkreading" to "Dark Reading",
            "cisa-advisories" to "CISA Advisories",
            "projectzero" to "Google Project Zero",
            "securelist" to "Securelist",
            "talos" to "Cisco Talos",
            "unit42" to "Unit 42",
            "microsoft-security" to "Microsoft Security",
        )
        for ((id, name) in expected) {
            assertEquals(name, sourceLabel(id), "sourceId $id")
        }
    }

    @Test
    fun unknownSourceIdFallsBackVerbatim() {
        assertEquals("future-vendor-feed", sourceLabel("future-vendor-feed"))
    }

    // --- date & timestamp formatting ---------------------------------------

    @Test
    fun validUtcDatesAndTimestampsFormatCleanlyAndInvalidPassThroughVerbatim() {
        assertEquals("25 December 2026", formatDateUtc("2026-12-25"))
        assertEquals("6 August 2026", formatDateUtc("2026-08-06"))
        assertEquals("2026-02-30", formatDateUtc("2026-02-30"))
        assertEquals("not-a-date", formatDateUtc("not-a-date"))

        assertEquals("25 December 2026 18:14 UTC", formatDateTimeUtc("2026-12-25T18:14:09.683Z"))
        assertEquals("6 August 2026 06:00 UTC", formatDateTimeUtc("2026-08-06T06:00:00+00:00"))
        assertEquals("2026-12-25T18:14:00+02:00", formatDateTimeUtc("2026-12-25T18:14:00+02:00"))
        assertEquals("unreadable", formatDateTimeUtc("unreadable"))
    }

    @Test
    fun editionDateLineCombinesDateAndGeneratedTimestamp() {
        assertEquals(
            "Edition 25 December 2026 · Generated 25 December 2026 18:14 UTC",
            editionDateLine(digest()),
        )
    }

    // --- CISA required action & qualified due date -------------------------

    @Test
    fun formatCisaDueDateQualifiesCatalogDeadline() {
        assertEquals(
            "CISA catalog due date: 2026-11-13 (not a universal deadline).",
            formatCisaDueDate("2026-11-13"),
        )
    }

    @Test
    fun importantVulnerabilityLinesSurfaceKevActionDueDateAndPriorityOrdering() {
        val highOnly = VulnerabilityIntelligence(
            id = "CVE-2026-0001",
            knownExploited = false,
            kev = null,
            nvd = NvdEnrichment(CvssMetric(score = 8.1, severity = "HIGH")),
            provenance = VulnerabilityProvenance(
                cisaKev = CisaKevProvenance("not_found", "https://cisa.test/kev"),
                nvd = NvdProvenance("found", "https://nvd.test/CVE-2026-0001"),
            ),
        )
        val kevEntry = VulnerabilityIntelligence(
            id = "CVE-2026-0002",
            knownExploited = true,
            kev = KevEnrichment(
                knownRansomwareCampaignUse = "Known",
                requiredAction = "Apply vendor mitigations per BOD 26-04.",
                dueDate = "2026-11-13",
            ),
            nvd = NvdEnrichment(CvssMetric(score = 9.8, severity = "CRITICAL")),
            provenance = VulnerabilityProvenance(
                cisaKev = CisaKevProvenance("found", "https://cisa.test/kev"),
                nvd = NvdProvenance("found", "https://nvd.test/CVE-2026-0002"),
            ),
        )
        val mediumIgnored = VulnerabilityIntelligence(
            id = "CVE-2026-0003",
            knownExploited = false,
            kev = null,
            nvd = NvdEnrichment(CvssMetric(score = 5.3, severity = "MEDIUM")),
            provenance = VulnerabilityProvenance(
                cisaKev = CisaKevProvenance("not_found", "https://cisa.test/kev"),
                nvd = NvdProvenance("found", "https://nvd.test/CVE-2026-0003"),
            ),
        )

        val lines = importantVulnerabilityLines(
            listOf(storyWithCves(highOnly, mediumIgnored, kevEntry)),
        )

        assertEquals(listOf("CVE-2026-0002", "CVE-2026-0001"), lines.map { it.id })

        val kevLine = lines[0]
        assertEquals(
            "CVE-2026-0002 / CVSS 9.8 / Critical / CISA KEV / CISA ransomware use: Known",
            kevLine.text,
        )
        assertEquals("Apply vendor mitigations per BOD 26-04.", kevLine.requiredAction)
        assertEquals("2026-11-13", kevLine.dueDate)
        assertEquals("https://nvd.test/CVE-2026-0002", kevLine.href)

        val highLine = lines[1]
        assertEquals("CVE-2026-0001 / CVSS 8.1 / High", highLine.text)
        assertNull(highLine.requiredAction)
        assertNull(highLine.dueDate)
    }

    @Test
    fun kevEntryWithoutNvdFallsBackToCisaCatalogUrlAndNotesNvdUnavailable() {
        val kevOnly = VulnerabilityIntelligence(
            id = "CVE-2026-9999",
            knownExploited = true,
            kev = KevEnrichment(requiredAction = "Discontinue use if unpatched.", dueDate = "2026-12-31"),
            nvd = null,
            provenance = VulnerabilityProvenance(
                cisaKev = CisaKevProvenance("found", "https://cisa.test/kev"),
                nvd = NvdProvenance("unavailable", "https://nvd.test/CVE-2026-9999"),
            ),
        )

        val line = importantVulnerabilityLines(listOf(storyWithCves(kevOnly))).single()
        assertEquals("CVE-2026-9999 / CISA KEV / NVD unavailable", line.text)
        assertEquals("https://cisa.test/kev", line.href)
        assertEquals("Discontinue use if unpatched.", line.requiredAction)
        assertEquals("2026-12-31", line.dueDate)
    }

    // --- source-status summary ---------------------------------------------

    @Test
    fun historicalEditionWithoutCollectionDisclosesMissingMetadata() {
        val healthy = summarizeSources(digest(collection = null, stats = stats(12, 12)))
        assertEquals("12 of 12 sources OK (stored total)", healthy.summary)
        assertFalse(healthy.hasWarning)
        assertTrue(healthy.disclosure!!.contains("not recorded"))
        assertTrue(healthy.issues.isEmpty())

        val partial = summarizeSources(digest(collection = null, stats = stats(12, 10)))
        assertEquals("10 of 12 sources OK (stored total)", partial.summary)
        assertTrue(partial.hasWarning)
        assertTrue(partial.disclosure!!.contains("not recorded"))
    }

    @Test
    fun allOkCollectionProducesCompactSummaryWithoutWarnings() {
        val rows = listOf(
            CollectionSource("krebs", "2026-12-25T18:14:00Z", "ok", 10, 0),
            CollectionSource("bleepingcomputer", "2026-12-25T18:14:00Z", "ok", 15, 0),
        )
        val summary = summarizeSources(digest(collection = rows, stats = stats(configured = 2, ok = 2)))
        assertEquals("2 sources configured; feeds 2 with entries", summary.summary)
        assertFalse(summary.hasWarning)
        assertNull(summary.disclosure)
        assertTrue(summary.issues.isEmpty())
    }

    @Test
    fun failedEmptyAndUnknownFeedsAreHighlightedOrderedBySeverity() {
        val rows = listOf(
            CollectionSource("krebs", "2026-12-25T18:14:00Z", "ok", 10, 0),
            CollectionSource("projectzero", "2026-12-25T18:14:00Z", "empty", 0, 1),
            CollectionSource("darkreading", "2026-12-25T18:14:00Z", "failed", 0, 0),
            CollectionSource("future-feed", "2026-12-25T18:14:00Z", "throttled", 0, 0),
        )
        val summary = summarizeSources(digest(collection = rows, stats = stats(configured = 4, ok = 1)))

        assertEquals(
            "4 sources configured; feeds 1 with entries, 1 empty, 1 failed, 1 unknown",
            summary.summary,
        )
        assertTrue(summary.hasWarning)
        assertNull(summary.disclosure)
        assertEquals(
            listOf("UNKNOWN", "FAILED", "EMPTY"),
            summary.issues.map { it.tag },
        )
        assertEquals(
            listOf("future-feed", "Dark Reading", "Google Project Zero"),
            summary.issues.map { it.sourceName },
        )
        assertTrue(summary.issues[0].detail.contains("unrecognised status \"throttled\""))
        assertTrue(summary.issues[1].detail.contains("fetch failed; checked 25 December 2026 18:14 UTC"))
        assertTrue(summary.issues[2].detail.contains("no usable entries; checked 25 December 2026 18:14 UTC; 1 entry skipped"))
    }
}
