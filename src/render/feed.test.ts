import assert from 'node:assert/strict';
import { test } from 'node:test';
import { atomFeed, DEFAULT_SITE_URL, escapeXml, FEED_LIMIT, type FeedEdition } from './feed.js';

function article(date: string, over: Partial<Extract<FeedEdition, { mode: 'article' }>> = {}): FeedEdition {
  return {
    date,
    generatedAt: `${date}T12:00:00.000Z`,
    mode: 'article',
    headline: `Headline for ${date}`,
    standfirst: `Standfirst for ${date}.`,
    ...over,
  };
}

function digest(date: string, titles: string[] = ['First story', 'Second story']): FeedEdition {
  return {
    date,
    generatedAt: `${date}T12:00:00.000Z`,
    mode: 'digest',
    items: titles.map((title) => ({ title })),
  };
}

test('generates a valid Atom 1.0 feed for articles and digests', () => {
  const editions: FeedEdition[] = [
    digest('2026-08-05', ['Alpha', 'Beta', 'Gamma', 'Delta']),
    article('2026-08-06', {
      headline: 'Router <zero-day> & "chaos"',
      standfirst: "CISA added CVE-2026-0001; vendors' patches are out.",
    }),
  ];

  const xml = atomFeed(editions);
  assert.match(xml, /^<\?xml version="1\.0" encoding="utf-8"\?>/);
  assert.match(xml, /<feed xmlns="http:\/\/www\.w3\.org\/2005\/Atom">/);
  assert.match(xml, new RegExp(`<id>${DEFAULT_SITE_URL}/</id>`));
  assert.match(xml, /<title>Daily Security News<\/title>/);
  assert.match(xml, new RegExp(`<link rel="self" type="application/atom\\+xml" href="${DEFAULT_SITE_URL}/feed\\.xml"/>`));
  assert.match(xml, new RegExp(`<link rel="alternate" type="text/html" href="${DEFAULT_SITE_URL}/"/>`));
  assert.match(xml, /<updated>2026-08-06T12:00:00\.000Z<\/updated>/);
  assert.match(xml, /<author>\s*<name>Daily Security News<\/name>\s*<\/author>/);

  // Newest edition appears first, without mutating the input array.
  assert.equal(editions[0]?.date, '2026-08-05');
  assert.ok(xml.indexOf('2026-08-06.html') < xml.indexOf('2026-08-05.html'));

  // Article entry uses headline, standfirst, stable canonical id & link, XML-escaped.
  assert.match(xml, /<id>https:\/\/daily-security-news\.vercel\.app\/2026-08-06\.html<\/id>/);
  assert.match(xml, /<title>Router &lt;zero-day&gt; &amp; &quot;chaos&quot;<\/title>/);
  assert.match(xml, /<summary>CISA added CVE-2026-0001; vendors&apos; patches are out\.<\/summary>/);

  // Digest entry uses formatted date title and concise story preview.
  assert.match(xml, /<title>Security digest — 5 August 2026<\/title>/);
  assert.match(xml, /<summary>Automated chronological digest \(4 stories\): Alpha; Beta; Gamma \(\+1 more\)\.<\/summary>/);
});

test('caps the feed at the newest 30 editions and strips trailing slashes on custom siteUrl', () => {
  const editions: FeedEdition[] = [];
  for (let day = 1; day <= 35; day += 1) {
    const month = day <= 31 ? '08' : '09';
    const d = String(day <= 31 ? day : day - 31).padStart(2, '0');
    editions.push(article(`2026-${month}-${d}`));
  }

  const xml = atomFeed(editions, 'https://example.test/sec///');
  const entries = [...xml.matchAll(/<entry>/g)];
  assert.equal(entries.length, FEED_LIMIT);
  assert.match(xml, /<id>https:\/\/example\.test\/sec\/2026-09-04\.html<\/id>/);
  assert.match(xml, /<id>https:\/\/example\.test\/sec\/2026-08-06\.html<\/id>/);
  assert.doesNotMatch(xml, /2026-08-05\.html/);
  assert.match(xml, /<link rel="self" type="application\/atom\+xml" href="https:\/\/example\.test\/sec\/feed\.xml"\/>/);
});

test('handles empty edition list and empty digest deterministically', () => {
  const empty = atomFeed([]);
  assert.match(empty, /<updated>1970-01-01T00:00:00\.000Z<\/updated>/);
  assert.doesNotMatch(empty, /<entry>/);

  const quiet = atomFeed([digest('2026-08-06', [])]);
  assert.match(quiet, /<summary>Automated chronological digest\. No stories were published in this edition\.<\/summary>/);
});

test('escapeXml escapes XML entities and strips forbidden XML 1.0 control characters', () => {
  assert.equal(escapeXml(`a\u0000b\u0008c\t\nd\u001Fe&<>"'`), 'abc\t\nde&amp;&lt;&gt;&quot;&apos;');
});

test('rejects invalid siteUrl, malformed date, or unreadable generatedAt', () => {
  assert.throws(() => atomFeed([], 'javascript:alert(1)'), /HTTP/);
  assert.throws(() => atomFeed([article('not-a-date')]), /malformed date/);
  assert.throws(() => atomFeed([article('2026-08-06', { generatedAt: 'nope' })]), /unreadable generatedAt/);
});
