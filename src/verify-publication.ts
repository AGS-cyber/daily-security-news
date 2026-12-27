import { readFile } from 'node:fs/promises';
import { assertFreshPublication, resolveEditionDate, verifyDeployment } from './publication.js';
const now = new Date();
const date = resolveEditionDate(process.env['EDITION_DATE'], now);
const record = JSON.parse(await readFile(`site/editions/${date}.json`, 'utf8'));
assertFreshPublication(record, date, now);
if (process.argv[2]) await verifyDeployment(process.argv[2], record);
console.log(`Verified ${date} ${record.generatedAt}`);
