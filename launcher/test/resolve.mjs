// Resolves every version Mojang has ever published for Windows, both kinds of Mac and Linux, and looks for gaps.
import os from 'node:os';
import path from 'node:path';
import fs from 'node:fs';
process.env.HOLLOW_HOME ||= path.join(os.tmpdir(), 'hollow-resolve');
process.env.HOLLOW_MINECRAFT ||= path.join(process.env.HOLLOW_HOME, 'mc');
const V = await import('../src/engine/versions.js');
const J = await import('../src/engine/java.js');
const PCS = [{ os: 'windows', arch: 'x86_64', version: '10.0.22631' }, { os: 'osx', arch: 'arm64', version: '25.1.0' }, { os: 'osx', arch: 'x86_64', version: '23.1.0' }, { os: 'linux', arch: 'x86_64', version: '6.8.0' }];
const KNOWN = new Set('auth_player_name version_name game_directory assets_root assets_index_name auth_uuid auth_access_token clientid auth_xuid user_type version_type user_properties auth_session game_assets natives_directory launcher_name launcher_version classpath resolution_width resolution_height quickPlayPath quickPlaySingleplayer quickPlayMultiplayer quickPlayRealms library_directory classpath_separator'.split(' '));
const m = await V.manifest(), bad = [], javas = {};
let i = 0, n = 0;
await Promise.all(Array.from({ length: 24 }, async () => {
	while (i < m.versions.length) {
		const id = m.versions[i++].id;
		try {
			const v = await V.describe(id);
			for (const real of PCS) {
				const pc = V.chip(v, real), l = V.libraries(v, pc), tag = `${id} ${real.os}-${real.arch}`;
				if (!l.classpath.length) bad.push(`${tag}: no libraries`);
				const nat = l.natives.length + l.classpath.filter(c => /natives/.test(c)).length;
				if (!nat) bad.push(`${tag}: no natives`);
				if (l.files.some(f => !f.url?.startsWith('https://'))) bad.push(`${tag}: address missing`);
				if (pc.arch === 'arm64' && l.classpath.some(c => /natives-macos\.jar$/.test(c))) bad.push(`${tag}: Intel natives on ARM`);
				for (const a of [...V.list(v.arguments?.jvm, pc), ...V.list(v.arguments?.game, pc, { has_quick_plays_support: true, is_quick_play_multiplayer: true }), ...(v.minecraftArguments || '').split(' ')]) for (const [, k] of a.matchAll(/\$\{([^}]+)\}/g)) if (!KNOWN.has(k)) bad.push(`${tag}: unknown placeholder ${k}`);
				const j = await J.runtime(v, pc).catch(e => ({ e }));
				if (j.e) bad.push(`${tag}: ${j.e.message}`); else (javas[`${j.component} ${j.plat}`] ||= []).push(id);
			}
			if (!v.assetIndex) bad.push(`${id}: no assets`);
			n++;
		} catch (e) {
			bad.push(`${id}: ${e.message}`);
		}
	}
}));
console.log(`${n} of ${m.versions.length} versions resolved for ${PCS.length} kinds of computer`);
for (const [k, v] of Object.entries(javas)) console.log(`  ${k}: ${v.length} (${v.at(-1)} to ${v[0]})`);
console.log(bad.length ? `${bad.length} problems:\n${bad.slice(0, 40).join('\n')}` : 'no problems');
fs.writeFileSync(path.join(process.env.HOLLOW_HOME, 'bad.json'), JSON.stringify(bad));
