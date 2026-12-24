import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { at, readJson, writeJson } from './paths.js';

/** Where Potato's Cafe is, known from the start. The part inside of the game knows the same address. */
export const CAFE = 'play.potato-smp.net';
/** Two typing mistakes that older versions had built in. The cafe has never been there, and one day a stranger could be. */
export const WRONG = ['play.potat-smp.net', 'play.potato-sm.net'];

const DEFAULTS = {
	v: 4,
	welcome: true,
	settings: {
		memory: 0,             // GB, 0 lets Hollow choose
		args: '',
		after: 'hide',         // what the launcher does while the game runs: hide, keep or close
		way: 'auto',           // who signs the player in: auto (Hollow) or official (the Minecraft Launcher)
		stay: true,            // keeps the sign-in of the Minecraft Launcher until it runs out
		share: true,           // worlds, packs and screenshots of the normal Minecraft folder
		gpu: true,             // Windows laptops: ask for the fast graphics card
		warm: true,            // gets the game ready while the launcher is open
		width: 0, height: 0, fullscreen: false,
		clientId: '',
		motion: true,
		sounds: true,
	},
	cafe: { name: "Potato's Cafe", address: '', game: '26.3' }, // an address only when the player has typed one in
	profiles: [],
	current: null,
	accounts: [],
	account: null,
	refused: null,             // a client ID that Mojang has not approved, and when it said so
	news: null,                // what the project says about itself: the newest version, and its client ID, and where the cafe is
};

const file = () => at('launcher.json');
let state = null, timer = null;
const listeners = new Set();

export function load() {
	if (state) return state;
	const saved = readJson(file(), {});
	// before 1.0.1 the address was missing, or a guess from the player's own server list
	if (saved.v === 1 || WRONG.includes(saved.cafe?.address)) delete saved.cafe?.address;
	if (WRONG.includes(saved.news?.cafe)) delete saved.news.cafe;
	// before 1.1.0 the Minecraft Launcher had to start every game, and this was the usual choice
	if (saved.v < 3 && saved.settings) saved.settings.way = 'auto';
	state = { ...structuredClone(DEFAULTS), ...saved, v: DEFAULTS.v, settings: { ...DEFAULTS.settings, ...saved.settings }, cafe: { ...DEFAULTS.cafe, ...saved.cafe } };
	return state;
}

export function save() {
	for (const l of listeners) l(state);
	clearTimeout(timer);
	timer = setTimeout(flush, 250);
}

export function flush() {
	clearTimeout(timer);
	timer = null;
	if (state) writeJson(file(), state);
}

export const onChange = fn => { listeners.add(fn); return () => listeners.delete(fn); };

/** Where the cafe is for everybody: what the project says right now, or what is built in. */
export const usual = () => load().news?.cafe || CAFE;

/** The cafe, with the address that counts. The player's own choice comes first. */
export const cafe = () => { const c = load().cafe; return { ...c, address: c.address || usual() }; };

export const profile = id => load().profiles.find(p => p.id === id) || null;

export function current() {
	const s = load();
	return profile(s.current) || s.profiles[0] || null;
}

export const LOOKS = ['gem', 'pickaxe', 'swords', 'sword', 'shield', 'crown', 'coffee', 'flame', 'moon', 'star', 'sparkles', 'wand-sparkles', 'heart', 'tree-pine', 'mountain', 'compass', 'rocket', 'ghost', 'skull', 'rabbit', 'bomb', 'snowflake', 'gamepad-2', 'drumstick'];

/** Makes a new profile. The folder name stays readable, for people who look into it. */
export function create({ name, game, loader = 'fabric', hollow = true, icon, hue }) {
	const s = load();
	name = String(name || `Minecraft ${game}`).trim().slice(0, 48);
	const plain = name.toLowerCase().replace(/[^a-z0-9.]+/g, '-').replace(/^[-.]+/, '').slice(0, 32).replace(/[-.]+$/, '') || 'profile';
	// Windows keeps these names for itself
	const base = /^(con|prn|aux|nul|com\d|lpt\d)(\.|$)/.test(plain) ? `my-${plain}` : plain;
	let id = base;
	for (let i = 2; profile(id) || fs.existsSync(at('profiles', id)); i++) id = `${base}-${i}`;
	const p = { id, name, game, loader, loaderVersion: null, hollow, icon: LOOKS.includes(icon) ? icon : 'gem', hue: Number.isFinite(hue) ? hue : 270, created: Date.now(), played: 0, seconds: 0, starts: 0, memory: 0, args: '', share: null };
	s.profiles.push(p);
	s.current ||= id;
	save();
	return p;
}

export function change(id, patch) {
	const p = profile(id);
	if (!p) throw new Error('This profile is gone');
	for (const k of ['name', 'game', 'loader', 'loaderVersion', 'hollow', 'icon', 'hue', 'memory', 'args', 'share', 'played', 'seconds', 'starts', 'ready', 'boosted', 'listed']) if (k in patch) p[k] = patch[k];
	save();
	return p;
}

export const fingerprint = (...x) => crypto.createHash('sha1').update(JSON.stringify(x)).digest('hex').slice(0, 16);
export const plans = id => path.join(at('profiles', id), '.hollow', 'plan.json');
