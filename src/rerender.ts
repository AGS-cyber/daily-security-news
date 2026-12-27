import { mkdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { atomFeed } from './render/feed.js';
import { archivePage } from './render/html.js';
import { adjacentDates, loadEditions, renderEdition } from './render/site.js';

const EDITIONS_DIR = 'data/editions';
const SITE_DIR = 'site';

/**
 * Rebuild every page from the stored editions.
 *
 * A normal run rewrites today's dated page, the previous edition's dated page
 * (for its forward link), `index.html`, `archive.html`, and `feed.xml`, so a
 * change under `render/` leaves older dated pages on the old markup. Nothing
 * detects that: the stale pages still render, just in last month's design.
 *
 * This is the fix, and it is not the same as regenerating. It touches no
 * network, calls no model, and never writes `seen.json`; the edition pages are
 * a pure function of `data/editions`, which is why the editions are the
 * record. Every edition is validated on the way through — `loadEditions` reads
 * every file on disk and throws on any it cannot read.
 *
 * One exception to the purity: `archive.html` carries a "Generated <now>"
 * footer, so it comes out one line different on every run even when nothing
 * changed. That stamp is honest — the archive really is rebuilt each time —
 * but it means a re-render is never a no-op in git.
 */
async function rerender(): Promise<void> {
  const { entries, byDate } = await loadEditions(EDITIONS_DIR);
  const dates = [...byDate.keys()].sort();
  if (dates.length === 0) throw new Error(`no editions in ${EDITIONS_DIR} — nothing to re-render`);

  await mkdir(SITE_DIR, { recursive: true });
  const jsonDir = join(SITE_DIR, 'editions');
  await mkdir(jsonDir, { recursive: true });

  // Ascending, so the newest edition is the one that lands in index.html.
  for (const date of dates) {
    const edition = byDate.get(date)!;
    const adjacent = adjacentDates(dates, date);
    await writeFile(
      join(SITE_DIR, `${date}.html`),
      renderEdition(edition, { role: 'edition', ...adjacent }),
      'utf8',
    );
    await writeFile(join(jsonDir, `${date}.json`), JSON.stringify(edition, null, 2) + '\n', 'utf8');
    console.log(`rerender    ${date}`);
  }

  const latestDate = dates.at(-1)!;
  const latestEdition = byDate.get(latestDate)!;
  await writeFile(
    join(SITE_DIR, 'index.html'),
    renderEdition(latestEdition, { role: 'latest', ...adjacentDates(dates, latestDate) }),
    'utf8',
  );
  await writeFile(join(SITE_DIR, 'archive.html'), archivePage(entries), 'utf8');
  await writeFile(join(SITE_DIR, 'feed.xml'), atomFeed([...byDate.values()]), 'utf8');
  await writeFile(join(jsonDir, 'index.json'), JSON.stringify(entries, null, 2) + '\n', 'utf8');

  console.log(`rerender    ${dates.length} editions · index.html is ${latestDate}.json`);
}

try {
  await rerender();
} catch (err) {
  console.error(err instanceof Error ? (err.stack ?? err.message) : String(err));
  process.exitCode = 1;
}
