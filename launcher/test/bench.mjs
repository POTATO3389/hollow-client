// Compares start times: node test/bench.mjs <version> <rounds> "name=extra java arguments" ...
import { spawn } from 'node:child_process';
import path from 'node:path';
const [game, rounds, ...sets] = process.argv.slice(2);
const state = await import('../src/engine/state.js'), L = await import('../src/engine/launch.js');
state.load();
const p = state.load().profiles.find(q => q.name === `Test ${game} fabric`), plan = await L.prepare(p);
const who = { name: 'Potato', uuid: '00000000-0000-0000-0000-000000000000', token: '' };
async function once(extra) {
	const drop = extra.filter(a => a.startsWith('!')).map(a => new RegExp(a.slice(1))), add = extra.filter(a => !a.startsWith('!'));
	const { file, args } = L.command(plan, who), all = [...args.filter(a => !drop.some(d => d.test(a)))];
	all.splice(all.indexOf('-cp'), 0, ...add);
	const t = Date.now(), marks = {};
	return new Promise(done => {
		const c = spawn(file, all, { cwd: plan.cwd, stdio: ['ignore', 'pipe', 'pipe'] });
		const line = l => {
			const at = Date.now() - t;
			if (/Loading \d+ mods/.test(l.text)) marks.mods ??= at;
			if (/Backend library|Using Backend|Render Device|OpenGL Version|Initializing .* backend/i.test(l.text)) marks.window ??= at;
			if (/Reloading ResourceManager/.test(l.text)) marks.reload ??= at;
			if (/\[Hollow\] ready/.test(l.text)) { marks.ready = at; setTimeout(() => c.kill(process.env.SOFT ? 'SIGTERM' : 'SIGKILL'), 400); }
		};
		for (const s of [c.stdout, c.stderr]) { s.setEncoding('utf8'); s.on('data', L.reader(line)); }
		c.on('close', () => done(marks));
	});
}
for (const s of sets) {
	const i = s.indexOf('='), name = s.slice(0, i), extra = L.split(s.slice(i + 1)), all = [];
	for (let r = 0; r < Number(rounds); r++) all.push(await once(extra));
	const med = k => { const v = all.map(a => a[k]).filter(Boolean).sort((a, b) => a - b); return v[v.length >> 1]; };
	console.log(`${name.padEnd(26)} mods ${med('mods')}  window ${med('window')}  reload ${med('reload')}  READY ${med('ready')}   (${all.map(a => a.ready).join(', ')})`);
}
process.exit(0);
