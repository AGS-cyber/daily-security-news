package dev.dailysecuritynews.app.ui

import dev.dailysecuritynews.app.data.ArticleEdition
import dev.dailysecuritynews.app.data.CollectionSource
import dev.dailysecuritynews.app.data.DigestEdition
import dev.dailysecuritynews.app.data.Edition
import dev.dailysecuritynews.app.data.Story
import dev.dailysecuritynews.app.data.VulnerabilityIntelligence

/**
 * Pure presentation helpers for editions, mirroring `src/config/sources.ts`,
 * `src/render/format.ts`, `src/render/status.ts`, and
 * `src/render/vulnerabilities.ts`.
 *
 * Kept pure and separate from Compose screens so every formatting, mapping,
 * and disclosure rule is directly testable in `commonTest`.
 */

/**
 * Hand-maintained mirror of `src/config/sources.ts`. Unknown future source IDs
 * fall back verbatim via [sourceLabel] rather than failing or hiding the ID.
 */
internal val SOURCE_NAMES: Map<String, String> = mapOf(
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

internal fun sourceLabel(sourceId: String): String =
    SOURCE_NAMES[sourceId] ?: sourceId

internal fun plural(count: Int, one: String, many: String): String =
    "$count ${if (count == 1) one else many}"

private val ISO_DATE = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
private val ISO_UTC_TIMESTAMP =
    Regex("""^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?(Z|[+-]00:00)$""")

/** `YYYY-MM-DD` as `"6 August 2026"`; unreadable values are returned verbatim. */
internal fun formatDateUtc(date: String): String {
    val match = ISO_DATE.matchEntire(date) ?: return date
    val (yearText, monthText, dayText) = match.destructured
    val year = yearText.toIntOrNull() ?: return date
    val month = monthText.toIntOrNull() ?: return date
    val day = dayText.toIntOrNull() ?: return date
    if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return date
    return "$day ${MONTH_NAMES[month - 1]} $year"
}

/**
 * UTC ISO-8601 timestamp as `"25 December 2026 18:14 UTC"`. Unreadable values
 * or non-UTC offsets are returned verbatim rather than guessed at.
 */
internal fun formatDateTimeUtc(iso: String): String {
    val match = ISO_UTC_TIMESTAMP.matchEntire(iso) ?: return iso
    val (yearText, monthText, dayText, hourText, minuteText, secondText, _) = match.destructured
    val year = yearText.toIntOrNull() ?: return iso
    val month = monthText.toIntOrNull() ?: return iso
    val day = dayText.toIntOrNull() ?: return iso
    val hour = hourText.toIntOrNull() ?: return iso
    val minute = minuteText.toIntOrNull() ?: return iso
    val second = if (secondText.isEmpty()) 0 else (secondText.toIntOrNull() ?: return iso)
    if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return iso
    if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return iso
    return "$day ${MONTH_NAMES[month - 1]} $year $hourText:$minuteText UTC"
}

internal fun editionDateLine(edition: Edition): String =
    "Edition ${formatDateUtc(edition.date)} · Generated ${formatDateTimeUtc(edition.generatedAt)}"

internal fun editionStorySummary(edition: Edition): String = when (edition) {
    is ArticleEdition ->
        "${edition.selected.size} of ${plural(edition.stats.published, "story", "stories")} written up"
    is DigestEdition ->
        plural(edition.stats.published, "story", "stories")
}

internal data class SourceIssue(
    val tag: String,
    val sourceName: String,
    val detail: String,
    val status: String,
)

internal data class SourceStatusSummary(
    val summary: String,
    val hasWarning: Boolean,
    val disclosure: String?,
    val issues: List<SourceIssue>,
)

private fun statusRank(status: String): Int = when (status) {
    "failed" -> 0
    "empty" -> 1
    "ok" -> 2
    else -> -1
}

private fun formatSourceIssue(row: CollectionSource): SourceIssue {
    val (tag, statusText) = when (row.status) {
        "failed" -> "FAILED" to "fetch failed"
        "empty" -> "EMPTY" to "no usable entries"
        else -> "UNKNOWN" to "unrecognised status \"${row.status}\""
    }
    val skipped = if (row.skipped > 0) {
        "; ${plural(row.skipped, "entry", "entries")} skipped"
    } else {
        ""
    }
    return SourceIssue(
        tag = tag,
        sourceName = sourceLabel(row.sourceId),
        detail = "$statusText; checked ${formatDateTimeUtc(row.attemptedAt)}$skipped",
        status = row.status,
    )
}

/**
 * Compact source-status summary mirroring `src/render/status.ts`.
 *
 * Historical editions lack `collection`, so absence is disclosed explicitly
 * rather than presented as all-healthy. Any failed, empty, or unrecognised
 * source is surfaced in [SourceStatusSummary.issues] with unknown and failed
 * feeds listed first.
 */
internal fun summarizeSources(edition: Edition): SourceStatusSummary {
    val stats = edition.stats
    val rows = edition.collection
    if (rows == null) {
        val warn = stats.sourcesOk < stats.sourcesConfigured
        return SourceStatusSummary(
            summary = "${stats.sourcesOk} of ${stats.sourcesConfigured} sources OK (stored total)",
            hasWarning = warn,
            disclosure = "Per-source status was not recorded for this historical edition.",
            issues = emptyList(),
        )
    }

    if (rows.isEmpty()) {
        return SourceStatusSummary(
            summary = "0 of ${plural(stats.sourcesConfigured, "source", "sources")} recorded",
            hasWarning = true,
            disclosure = "No source results were recorded for this edition.",
            issues = emptyList(),
        )
    }

    val ok = rows.count { it.status == "ok" }
    val empty = rows.count { it.status == "empty" }
    val failed = rows.count { it.status == "failed" }
    val unknown = rows.size - ok - empty - failed

    val parts = mutableListOf("$ok with entries")
    if (empty > 0) parts += "$empty empty"
    if (failed > 0) parts += "$failed failed"
    if (unknown > 0) parts += "$unknown unknown"

    val issues = rows
        .withIndex()
        .filter { it.value.status != "ok" }
        .sortedWith(compareBy<IndexedValue<CollectionSource>>({ statusRank(it.value.status) }, { it.index }))
        .map { formatSourceIssue(it.value) }

    val countMismatch = rows.size != stats.sourcesConfigured
    val disclosure = if (countMismatch) {
        "${rows.size} of ${stats.sourcesConfigured} configured sources have a recorded result."
    } else {
        null
    }

    return SourceStatusSummary(
        summary = "${plural(stats.sourcesConfigured, "source", "sources")} configured; feeds ${parts.joinToString(", ")}",
        hasWarning = failed > 0 || empty > 0 || unknown > 0 || countMismatch,
        disclosure = disclosure,
        issues = issues,
    )
}

internal data class VulnerabilityLine(
    val id: String,
    val text: String,
    val href: String?,
    val requiredAction: String? = null,
    val dueDate: String? = null,
)

/**
 * Qualifies CISA KEV catalog due dates per `docs/design.md` §2 so they are
 * never presented as universal remediation deadlines.
 */
internal fun formatCisaDueDate(dueDate: String): String =
    "CISA catalog due date: $dueDate (not a universal deadline)."

internal fun importantVulnerabilityLines(stories: List<Story>): List<VulnerabilityLine> {
    val byId = linkedMapOf<String, VulnerabilityIntelligence>()
    for (story in stories) {
        for (cve in story.cves) {
            val current = byId[cve.id]
            if (current == null || (current.nvd == null && cve.nvd != null) ||
                (current.kev == null && cve.kev != null)
            ) {
                byId[cve.id] = cve
            }
        }
    }

    return byId.values
        .filter { cve ->
            val metric = cve.nvd?.cvss
            cve.knownExploited == true || metric?.severity == "CRITICAL" ||
                metric?.severity == "HIGH" || (metric?.score ?: -1.0) >= 7.0
        }
        .sortedWith(
            compareByDescending<VulnerabilityIntelligence> { it.knownExploited == true }
                .thenByDescending { it.nvd?.cvss?.score ?: -1.0 }
                .thenBy { it.id },
        )
        .map { cve ->
            val metric = cve.nvd?.cvss
            val labels = mutableListOf(cve.id)
            metric?.score?.let { score ->
                labels += "CVSS " + if (score % 1.0 == 0.0) "${score.toInt()}.0" else score.toString()
            }
            metric?.severity?.let {
                labels += it.lowercase().replaceFirstChar { first -> first.titlecase() }
            }
            if (cve.knownExploited == true) labels += "CISA KEV"
            if (cve.knownExploited == null) labels += "KEV status unavailable"
            if (cve.provenance.nvd.status == "unavailable") labels += "NVD unavailable"
            if (cve.provenance.nvd.status == "not_found") labels += "NVD record not found"
            if (cve.kev?.knownRansomwareCampaignUse?.lowercase() == "known") {
                labels += "CISA ransomware use: Known"
            }
            val href = when {
                cve.provenance.nvd.status == "found" -> cve.provenance.nvd.recordUrl
                cve.knownExploited == true -> cve.provenance.cisaKev.catalogUrl
                else -> null
            }
            val requiredAction = if (cve.knownExploited == true) {
                cve.kev?.requiredAction?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val dueDate = if (cve.knownExploited == true) {
                cve.kev?.dueDate?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            VulnerabilityLine(
                id = cve.id,
                text = labels.joinToString(" / "),
                href = href,
                requiredAction = requiredAction,
                dueDate = dueDate,
            )
        }
}
