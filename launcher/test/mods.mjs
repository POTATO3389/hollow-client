// Installs the speed mods and Hollow into the test profiles: node test/mods.mjs <version>...
const state = await import('../src/engine/state.js'), M = await import('../src/engine/mods.js');
state.load();
for (const game of process.argv.slice(2)) {
	const name = `Test ${game} fabric`, p = state.load().profiles.find(q => q.name === name) || state.create({ name, game });
	const t = Date.now(), r = await M.boost(p);
	console.log(game, `${Date.now() - t} ms`, 'added:', r.added.join(', '), '| missing:', r.missing.join(', '), '| own:', M.placeOwn(p));
	console.log('  ', M.list(p).map(m => `${m.name} ${m.version}${m.needed ? ' (needed)' : ''}`).join(', '));
	console.log('   updates:', (await M.updates(p)).length);
}
state.flush();
