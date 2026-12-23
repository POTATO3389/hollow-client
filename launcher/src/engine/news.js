import { address } from './cafe.js';
import { get, VERSION } from './net.js';
import * as state from './state.js';

// Tests bring their own; a finished launcher always asks the project.
const PLACE = () => process.env.HOLLOW_TEST_NEWS || 'https://raw.githubusercontent.com/POTATO3389/hollow-client/main/hollow.json';
export const PAGE = 'https://github.com/POTATO3389/hollow-client#download';

export const ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const NUMBER = /^\d{1,4}\.\d{1,4}\.\d{1,4}$/;

/** Is version a newer than version b? */
export function newer(a, b) {
	const [x, y] = [a, b].map(v => v.split('.').map(Number)), i = x.findIndex((n, k) => n !== y[k]);
	return i >= 0 && x[i] > y[i];
}

/**
 * Reads hollow.json, the one file with which the project reaches every launcher that is out there: the newest version, the ID
 * for signing in once Mojang has approved it, and where Potato's Cafe is, should it ever move.
 */
export async function look() {
	const j = await get(PLACE(), { tries: 2 }), s = state.load();
	const news = { version: NUMBER.test(j?.version) ? j.version : VERSION, clientId: ID.test(j?.clientId) ? j.clientId.toLowerCase() : '', cafe: address(j?.cafe)?.text || '' };
	if (s.news && Object.keys(news).every(k => news[k] === s.news[k])) return;
	s.news = news;
	state.save();
}

/** The version that is waiting, if there is a newer one. */
export const update = () => { const v = state.load().news?.version; return v && newer(v, VERSION) ? v : null; };
