// Checks that model.json matches model.fga, or rewrites it with --write.
// Needs @openfga/syntax-transformer: npm install --no-save @openfga/syntax-transformer@0.2.3
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { transformer } from '@openfga/syntax-transformer';

const dir = fileURLToPath(new URL('.', import.meta.url));
const expected =
  JSON.stringify(transformer.transformDSLToJSONObject(readFileSync(`${dir}model.fga`, 'utf8')), null, 2) + '\n';

if (process.argv.includes('--write')) {
  writeFileSync(`${dir}model.json`, expected);
} else if (readFileSync(`${dir}model.json`, 'utf8') !== expected) {
  console.error('model.json is out of date; run: node contracts/openfga/model-json.mjs --write');
  process.exit(1);
}
