// Prepares and starts a profile without the window: node test/play.mjs <version> [fabric|none] [seconds]
import fs from 'node:fs';
import path from 'node:path';
const [game, loader = 'fabric', seconds = '60', extra = ''] = process.argv.slice(2);
const state = await import('../src/engine/state.js'), L = await import('../src/engine/launch.js');
const { profileDir } = await import('../src/engine/paths.js');
state.load();
setInterval(() => {}, 1000);
const name = `Test ${game} ${loader}`;
const p = state.load().profiles.find(q => q.name === name) || state.create({ name, game, loader });
if (extra) state.change(p.id, { args: extra === '-' ? '' : extra });
let t = Date.now(), last = '';
let plan = L.ready(p);
if (!plan) plan = await L.prepare(p, { tell: q => { const s = q.total ? `${q.text} ${Math.round(q.done / 1e6)}/${Math.round(q.total / 1e6)} MB, ${q.count}/${q.files}` : q.text; if (s.slice(0, 22) !== last.slice(0, 22)) console.log('  ', s); last = s; } });
console.log(`prepared in ${Date.now() - t} ms, last: ${last}`);
for (const f of process.env.MODS?.split(',').filter(Boolean) || []) { fs.mkdirSync(path.join(profileDir(p.id), 'mods'), { recursive: true }); fs.copyFileSync(f, path.join(profileDir(p.id), 'mods', path.basename(f))); }
state.flush();
const lines = [];
await new Promise(async done => {
	const run = await L.start(p, plan, { name: 'Potato', uuid: '00000000-0000-0000-0000-000000000000', token: '', demo: !process.env.FULL }, {
		join: process.env.WORLD ? { world: process.env.WORLD } : process.env.SERVER ? { server: process.env.SERVER } : null,
		onLine: l => { lines.push(l); if (process.env.V || /ready|error|exception/i.test(l.text)) console.log(`  ${l.time || ''} ${l.level || ''} ${l.text}`.slice(0, 260)); },
		onReady: ms => { console.log(`READY after ${ms} ms`); if (process.env.STOP) setTimeout(() => process.kill(run.pid, 'SIGTERM'), Number(process.env.STOP)); },
		onExit: e => { console.log('exit', JSON.stringify(e)); if (e.code) console.log(L.explain(lines, profileDir(p.id), e.begun, e.code)); clearTimeout(timer); done(); },
	});
	const timer = setTimeout(() => process.kill(run.pid, 'SIGKILL'), Number(seconds) * 1000);
});
process.exit(0);
