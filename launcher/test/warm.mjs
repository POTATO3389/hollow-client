// Measures the start after pressing Play, cold and warm: node test/warm.mjs <version> [rounds]
const [game, rounds = '3'] = process.argv.slice(2);
const state = await import('../src/engine/state.js'), L = await import('../src/engine/launch.js');
state.load();
setInterval(() => {}, 1000);
const p = state.load().profiles.find(q => q.name === `Test ${game} fabric`), who = { name: 'Potato', uuid: '00000000-0000-0000-0000-000000000000', token: '' };
let plan = await L.prepare(p);
const pause = ms => new Promise(r => setTimeout(r, ms));
const cold = () => new Promise(async done => { const lines = []; const run = await L.start(p, plan, who, { onLine: l => lines.push(l), onReady: ms => { setTimeout(() => run.kill(), 300); done.ms = ms; }, onExit: () => { if (!done.ms) console.log(lines.slice(-12).map(l => l.text).join('\n')); done(done.ms); } }); });
const warm = () => new Promise(done => {
	const lines = [];
	const w = new L.Warm(p, plan, { onState: async w => {
		if (w.state === 'dead') { console.log(w.lines.slice(-30).map(l => l.text).join('\n')); return done([]); }
		if (w.state !== 'warm') return;
		const last = w.lines.find(l => /warm after/.test(l.text)).text, mem = Number(/VmRSS:\s+(\d+)/.exec((await import('node:fs')).readFileSync(`/proc/${w.child.pid}/status`, 'utf8'))?.[1]) / 1024;
		await pause(1500);
		let ms;
		const run = w.go(who, { onLine: l => lines.push(l), onReady: t => { ms = t; setTimeout(() => run.kill(), 300); }, onExit: () => { if (!ms) console.log(lines.slice(-30).map(l => l.text).join('\n')); done([ms, last, Math.round(mem)]); } });
	} });
});
const c = [], w = [];
for (let i = 0; i < Number(rounds); i++) c.push(await cold());
L.learn(p);
for (let i = 0; i < Number(rounds); i++) { const [ms, last, mem] = await warm(); w.push(ms); console.log('  ', last, `${mem} MB`); }
console.log(`${game}: cold ${c.join(', ')} ms   warm ${w.join(', ')} ms`);
state.flush();
process.exit(0);
