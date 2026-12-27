import { httpUrl } from '../url.js';
import { canonicalTime, formatDate, plural } from './format.js';

/** Canonical production origin used for Atom feed IDs and links. */
export const DEFAULT_SITE_URL = 'https://daily-security-news.vercel.app';

/** Maximum number of recent editions included in the static Atom feed. */
export const FEED_LIMIT = 30;

/** The fields needed to render one Atom entry; every `Edition` satisfies this. */
export type FeedEdition = {
  date: string;
  generatedAt: string;
} & (
  | { mode: 'article'; headline: string; standfirst: string }
  | { mode: 'digest'; items: readonly { title: string }[] }
);

const DATE = /^\d{4}-\d{2}-\d{2}$/;
const ILLEGAL_XML = /[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g;

/** Escape text for XML 1.0 element content and attributes, stripping illegal control chars. */
export function escapeXml(s: string): string {
  return s
    .replace(ILLEGAL_XML, '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function entryTitle(edition: FeedEdition): string {
  return edition.mode === 'article'
    ? edition.headline
    : `Security digest — ${formatDate(edition.date)}`;
}

function entrySummary(edition: FeedEdition): string {
  if (edition.mode === 'article') return edition.standfirst;
  const count = edition.items.length;
  if (count === 0) {
    return 'Automated chronological digest. No stories were published in this edition.';
  }
  const lead = `Automated chronological digest (${plural(count, 'story', 'stories')})`;
  const preview = edition.items.slice(0, 3).map((item) => item.title).join('; ');
  const more = count > 3 ? ` (+${count - 3} more)` : '';
  return `${lead}: ${preview}${more}.`;
}

function requireDate(date: string): string {
  if (!DATE.test(date)) {
    throw new Error(`feed edition has a malformed date: ${JSON.stringify(date)}`);
  }
  return date;
}

function requireUpdated(edition: FeedEdition): string {
  const iso = canonicalTime(edition.generatedAt);
  if (!iso) {
    throw new Error(
      `feed edition ${edition.date} has an unreadable generatedAt: ${JSON.stringify(edition.generatedAt)}`,
    );
  }
  return iso;
}

/**
 * Generates an Atom 1.0 (RFC 4287) feed for the newest [FEED_LIMIT] editions.
 *
 * Pure and deterministic: sorts a copy newest-first, validates dates and
 * timestamps rather than emitting broken XML, and uses stable canonical URLs
 * (`<siteUrl>/<YYYY-MM-DD>.html`) as entry IDs.
 */
export function atomFeed(
  editions: readonly FeedEdition[],
  siteUrl = DEFAULT_SITE_URL,
): string {
  const base = httpUrl(siteUrl).replace(/\/+$/, '');
  const recent = [...editions]
    .sort((a, b) => b.date.localeCompare(a.date))
    .slice(0, FEED_LIMIT);

  let latestMs = -Infinity;
  const entries = recent.map((edition) => {
    const date = requireDate(edition.date);
    const updated = requireUpdated(edition);
    const ms = Date.parse(updated);
    if (ms > latestMs) latestMs = ms;
    const url = `${base}/${date}.html`;
    return `  <entry>
    <id>${escapeXml(url)}</id>
    <title>${escapeXml(entryTitle(edition))}</title>
    <link rel="alternate" type="text/html" href="${escapeXml(url)}"/>
    <updated>${escapeXml(updated)}</updated>
    <summary>${escapeXml(entrySummary(edition))}</summary>
  </entry>`;
  });

  const feedUpdated = Number.isFinite(latestMs)
    ? new Date(latestMs).toISOString()
    : '1970-01-01T00:00:00.000Z';

  const entriesBlock = entries.length ? `\n${entries.join('\n')}` : '';

  return `<?xml version="1.0" encoding="utf-8"?>
<feed xmlns="http://www.w3.org/2005/Atom">
  <id>${escapeXml(`${base}/`)}</id>
  <title>Daily Security News</title>
  <subtitle>One daily security briefing covering what mattered in the previous 24 hours.</subtitle>
  <link rel="self" type="application/atom+xml" href="${escapeXml(`${base}/feed.xml`)}"/>
  <link rel="alternate" type="text/html" href="${escapeXml(`${base}/`)}"/>
  <updated>${escapeXml(feedUpdated)}</updated>
  <author>
    <name>Daily Security News</name>
  </author>${entriesBlock}
</feed>
`;
}
