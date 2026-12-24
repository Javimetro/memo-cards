// Prints what plan() in app.js gives, for RulesTest: node rules-check.js > app/src/test/resources/plan.json
const s = require('fs').readFileSync(__dirname + '/../app.js', 'utf8'), from = s.indexOf('const plan ='), src = s.slice(from, s.indexOf('\n};', from) + 3);
const plan = new Function('DAY', 'HOUR', src + 'return plan')(864e5, 36e5), out = [], NOW = 1798100000000;
for (const c of [{}, { days: .01, ease: 1.3 }, { days: .5, ease: 2.2 }, { days: 1, ease: 2.5 }, { days: 7, ease: 2.68 }, { days: 33.4, ease: 1.9 }, { days: 200, ease: 3 }, { days: 365, ease: 2.5 },
  // rated before they are due, at NOW
  { days: 7, ease: 2.68, last: NOW - 36e5, due: NOW + 6 * 864e5 }, { days: 60, ease: 2.5, last: NOW - 2 * 864e5, due: NOW + 58 * 864e5 }, { days: 30, ease: 1.4, last: NOW - 29 * 864e5, due: NOW + 1000 }]) for (const g of [0, .1, .25, .49, .5, .51, .75, .9, 1]) out.push({ c, g, ...plan(c, g, NOW) });
console.log(JSON.stringify(out));
