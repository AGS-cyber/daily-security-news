import { access, mkdir, readdir, readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import type { Edition } from '../types.js';
import type { ArchiveEntry } from './calendar.js';
import { atomFeed } from './feed.js';
import { archivePage, articlePage, digestPage, type PageOptions } from './html.js';

export interface LoadedEditions {
  /** Archive index entries, newest first. */
  entries: ArchiveEntry[];
  /** Validated full edition records, keyed by `YYYY-MM-DD`. */
  byDate: Map<string, Edition>;
}

export async function loadEditions(editionsDir: string): Promise<LoadedEditions> {
  const files = (await readdir(editionsDir)).filter((f) => f.endsWith('.json'));
  const entries: ArchiveEntry[] = [];
  const byDate = new Map<string, Edition>();

  for (const file of files) {
    const path = join(editionsDir, file);
    const parsed: unknown = JSON.parse(await readFile(path, 'utf8'));
    if (typeof parsed !== 'object' || parsed === null) {
      throw new Error(`${path} is not a JSON object`);
    }
    const record = parsed as {
      date?: unknown;
      generatedAt?: unknown;
      mode?: unknown;
      items?: unknown;
      headline?: unknown;
      standfirst?: unknown;
      selected?: unknown;
      alsoCollected?: unknown;
    };
    if (typeof record.date !== 'string') {
      throw new Error(`${path} is missing a string "date"`);
    }

    if (record.mode === 'article') {
      if (
        typeof record.headline !== 'string' ||
        typeof record.standfirst !== 'string' ||
        !Array.isArray(record.selected) ||
        !Array.isArray(record.alsoCollected)
      ) {
        throw new Error(
          `${path} is an article edition missing a string "headline", a string "standfirst", a "selected" array, or an "alsoCollected" array`,
        );
      }
      entries.push({
        date: record.date,
        mode: 'article',
        headline: record.headline,
        count: record.selected.length + record.alsoCollected.length,
      });
    } else if (record.mode === 'digest') {
      if (!Array.isArray(record.items)) {
        throw new Error(`${path} is a digest edition missing an "items" array`);
      }
      entries.push({ date: record.date, mode: 'digest', count: record.items.length });
    } else {
      throw new Error(`${path} has an unknown "mode": ${JSON.stringify(record.mode)}`);
    }

    if (typeof record.generatedAt !== 'string') {
      throw new Error(`${path} is missing a string "generatedAt"`);
    }

    byDate.set(record.date, parsed as Edition);
  }

  entries.sort((a, b) => b.date.localeCompare(a.date));
  return { entries, byDate };
}

export function adjacentDates(
  sortedAscDates: readonly string[],
  date: string,
): { prev?: string; next?: string } {
  const index = sortedAscDates.indexOf(date);
  if (index === -1) return {};
  const prev = index > 0 ? sortedAscDates[index - 1] : undefined;
  const next = index < sortedAscDates.length - 1 ? sortedAscDates[index + 1] : undefined;
  return {
    ...(prev ? { prev } : {}),
    ...(next ? { next } : {}),
  };
}

export function renderEdition(edition: Edition, options: PageOptions): string {
  return edition.mode === 'article' ? articlePage(edition, options) : digestPage(edition, options);
}

async function fileExists(path: string): Promise<boolean> {
  try {
    await access(path);
    return true;
  } catch {
    return false;
  }
}

export async function writeSite(
  edition: Edition,
  o: { siteDir: string; editionsDir: string; siteUrl?: string },
): Promise<string[]> {
  const { entries, byDate } = await loadEditions(o.editionsDir);
  byDate.set(edition.date, edition);
  const dates = [...byDate.keys()].sort();
  const adjacent = adjacentDates(dates, edition.date);

  await mkdir(o.siteDir, { recursive: true });

  // The dated page is a permalink that outlives tomorrow's run, so it must not
  // call itself the latest; only index.html does, with a live staleness check.
  const datedPath = join(o.siteDir, `${edition.date}.html`);
  const indexPath = join(o.siteDir, 'index.html');
  await writeFile(datedPath, renderEdition(edition, { role: 'edition', ...adjacent }), 'utf8');
  await writeFile(indexPath, renderEdition(edition, { role: 'latest', ...adjacent }), 'utf8');

  const written = [indexPath, datedPath];

  // If the immediately preceding edition already has a rendered HTML page,
  // re-render it so its "Next edition" link points forward to this edition.
  if (adjacent.prev) {
    const prevEdition = byDate.get(adjacent.prev);
    const prevPath = join(o.siteDir, `${adjacent.prev}.html`);
    if (prevEdition && (await fileExists(prevPath))) {
      await writeFile(
        prevPath,
        renderEdition(prevEdition, { role: 'edition', ...adjacentDates(dates, adjacent.prev) }),
        'utf8',
      );
      written.push(prevPath);
    }
  }

  const archivePath = join(o.siteDir, 'archive.html');
  await writeFile(archivePath, archivePage(entries), 'utf8');

  const feedPath = join(o.siteDir, 'feed.xml');
  await writeFile(feedPath, atomFeed([...byDate.values()], o.siteUrl), 'utf8');

  // The same records as `data/editions`, written under `site/` so Vercel
  // serves them over HTTP without any new infrastructure.
  const jsonDir = join(o.siteDir, 'editions');
  await mkdir(jsonDir, { recursive: true });

  const editionJsonPath = join(jsonDir, `${edition.date}.json`);
  await writeFile(editionJsonPath, JSON.stringify(edition, null, 2) + '\n', 'utf8');

  const indexJsonPath = join(jsonDir, 'index.json');
  await writeFile(indexJsonPath, JSON.stringify(entries, null, 2) + '\n', 'utf8');

  written.push(archivePath, feedPath, editionJsonPath, indexJsonPath);
  return written;
}
