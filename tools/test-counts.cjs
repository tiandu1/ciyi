const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const dir = path.join(root, 'app', 'build', 'test-results', 'testDebugUnitTest');
const files = fs.existsSync(dir)
  ? fs.readdirSync(dir).filter(name => name.endsWith('.xml')).map(name => path.join(dir, name))
  : [];
const totals = {suites: files.length, total: 0, failures: 0, errors: 0, skipped: 0};
for (const file of files) {
  const xml = fs.readFileSync(file, 'utf8');
  const tag = xml.match(/<testsuite\b[^>]*>/);
  if (!tag) throw new Error(`testsuite missing: ${file}`);
  const attrs = Object.fromEntries([...tag[0].matchAll(/([\w-]+)="([^"]*)"/g)].map(m => [m[1], m[2]]));
  totals.total += Number(attrs.tests || 0);
  totals.failures += Number(attrs.failures || 0);
  totals.errors += Number(attrs.errors || 0);
  totals.skipped += Number(attrs.skipped || 0);
}
if (process.argv.includes('--self-test')) {
  const control = {suites: 0, total: 0, failures: 0, errors: 0, skipped: 0};
  if (files.length === 0 || totals.total === 0 || JSON.stringify(control) === JSON.stringify(totals)) {
    throw new Error('test counter self-test failed');
  }
}
console.log(JSON.stringify(totals));
