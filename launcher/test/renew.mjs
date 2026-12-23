// A profile moves to another version and its mods follow: node test/renew.mjs
import fs from 'node:fs';
import path from 'node:path';
const state = await import('../src/engine/state.js'), M = await import('../src/engine/mods.js'), { profileDir } = await import('../src/engine/paths.js');
state.load();
const p = state.create({ name: 'Renew test', game: '26.3' }), dir = path.join(profileDir(p.id), 'mods');
const show = () => console.log('  ', M.list(p).map(m => `${m.on ? '' : '✗ '}${m.name} ${m.version}${m.waits ? ` (waits for ${m.waits})` : ''}`).join(' | '));
await M.boost(p);
const r0 = await M.add(p, ['appleskin', 'yacl', 'zoomify', 'krypton', 'continuity'].map(id => ({ id })));
console.log('added', r0.added.join(', '), '| missing', r0.missing.join(', '));
// one mod nobody knows, for exactly this version, and one the player has switched off
fs.mkdirSync('/tmp/hollow-odd', { recursive: true });
fs.writeFileSync('/tmp/hollow-odd/fabric.mod.json', JSON.stringify({ schemaVersion: 1, id: 'oddmod', version: '1.0', name: 'Odd mod', depends: { minecraft: '~26.3' } }));
(await import('node:child_process')).execFileSync('zip', ['-qj', path.join(dir, 'oddmod.jar'), '/tmp/hollow-odd/fabric.mod.json']);
M.toggle(p, 'mod', M.list(p).find(m => m.slug === 'continuity').file, false);
show();
for (const game of ['26.4.1', '1.21.11', '26.3']) {
	state.change(p.id, { game });
	const t = Date.now(), r = await M.renew(p), b = await M.boost(p);
	console.log(`→ ${game} in ${Date.now() - t} ms: ${r.fresh} new files, waiting: ${r.waiting.join(', ') || 'none'}; speed mods missing: ${b.missing.join(', ') || 'none'}`);
	show();
	const twice = new Map();
	for (const m of M.list(p)) twice.set(m.id, (twice.get(m.id) || 0) + 1);
	for (const [id, n] of twice) if (n > 1) console.log('   TWICE:', id);
}
state.flush();
