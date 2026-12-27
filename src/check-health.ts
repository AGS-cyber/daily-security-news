import { access, appendFile, readFile, readdir } from 'node:fs/promises';
import { join } from 'node:path';
import { auditEditions, editionHealth, previousUtcDate, scheduleWarnings } from './health.js';
import { assertFreshPublication, parseEditionDate, resolveEditionDate } from './publication.js';
import { escapeHtml } from './render/escape.js';
import type { Edition } from './types.js';

const directory = process.env['EDITIONS_DIR'] ?? 'data/editions';
if (process.argv.includes('--history')) {
  const files = (await readdir(directory)).filter((file) => /^\d{4}-\d{2}-\d{2}\.json$/.test(file)).sort();
  const editions = await Promise.all(files.map(async (file) => JSON.parse(await readFile(join(directory, file), 'utf8')) as Edition));
  console.log(JSON.stringify(auditEditions(editions), null, 2));
} else {
  const now = new Date();
  const date = process.argv[2] !== undefined
    ? parseEditionDate(process.argv[2])
    : resolveEditionDate(process.env['EDITION_DATE'], now);
  const edition = JSON.parse(await readFile(join(directory, `${date}.json`), 'utf8')) as Edition;
  assertFreshPublication(edition, date, now);
  const issues = editionHealth(edition);
  let hasPreviousEdition = true;
  try {
    await access(join(directory, `${previousUtcDate(date)}.json`));
  } catch (err) {
    if ((err as NodeJS.ErrnoException).code === 'ENOENT') hasPreviousEdition = false;
    else throw err;
  }
  const warnings = scheduleWarnings(edition, { hasPreviousEdition });
  const lines = [
    `${date}: ${issues.length ? 'DEGRADED' : 'healthy'} (${edition.mode}, ${edition.stats.published} stories, ${edition.stats.sourcesOk}/${edition.stats.sourcesConfigured} sources)`,
    ...issues.map((issue) => `${issue.stage}${issue.sourceId ? `/${issue.sourceId}` : ''}: ${issue.message}`),
    ...warnings.map((warning) => `warning/${warning.stage}: ${warning.message}`),
  ];
  const summary = `${lines.join('\n')}\n`;
  console.log(summary);
  // Escaping prevents source-provided text from becoming markup in the job summary.
  if (process.env['GITHUB_STEP_SUMMARY']) await appendFile(process.env['GITHUB_STEP_SUMMARY'], `<pre>${escapeHtml(summary)}</pre>\n`);
  if (issues.length > 0) process.exitCode = 1;
}
