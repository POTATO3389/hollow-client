import { cached, get } from './net.js';

const API = 'https://api.modrinth.com/v2';
const TYPES = { mod: 'mod', resourcepack: 'resourcepack', shader: 'shader', modpack: 'modpack' };

const q = o => Object.entries(o).filter(([, v]) => v !== undefined && v !== null && v !== '').map(([k, v]) => `${k}=${encodeURIComponent(typeof v === 'string' ? v : JSON.stringify(v))}`).join('&');

/** Searches Modrinth. Only shows what runs on the given version. */
export function search({ query = '', type = 'mod', game, loader, categories = [], sort = 'relevance', offset = 0, limit = 24, side } = {}) {
	const facets = [[`project_type:${TYPES[type] || 'mod'}`]];
	if (game) facets.push([`versions:${game}`]);
	if (loader && (type === 'mod' || type === 'modpack')) facets.push([`categories:${loader}`]);
	for (const c of categories) facets.push([`categories:${c}`]);
	if (type === 'mod' && side !== 'any') facets.push(['client_side:required', 'client_side:optional']);
	const url = `${API}/search?${q({ query, facets, index: sort, offset, limit })}`;
	return cached(url, { fresh: 300, stale: 3600 });
}

export const project = id => cached(`${API}/project/${encodeURIComponent(id)}`, { fresh: 1800, stale: 7 * 86400 });
export const projects = async ids => ids.length ? cached(`${API}/projects?${q({ ids: [...new Set(ids)].sort() })}`, { fresh: 3600, stale: 7 * 86400 }) : [];
export const team = id => cached(`${API}/project/${encodeURIComponent(id)}/members`, { fresh: 86400, stale: 30 * 86400 });
export const version = id => cached(`${API}/version/${encodeURIComponent(id)}`, { fresh: 7 * 86400, stale: 365 * 86400 });
export const categories = () => cached(`${API}/tag/category`, { fresh: 7 * 86400, stale: 365 * 86400 });

const LOADERS = { mod: l => [l], modpack: l => [l], resourcepack: () => ['minecraft'], shader: () => ['iris', 'optifine', 'canvas', 'vanilla'] };

/** The files of a project for one version of the game, newest first. */
export function versions(id, { type = 'mod', game, loader = 'fabric' } = {}) {
	return cached(`${API}/project/${encodeURIComponent(id)}/version?${q({ loaders: LOADERS[type]?.(loader), game_versions: game ? [game] : undefined })}`, { fresh: 900, stale: 86400 });
}

/** The version to install: a finished one if there is any, otherwise the newest test version. */
export const best = list => list.find(v => v.version_type === 'release') || list.find(v => v.version_type === 'beta') || list[0] || null;

/** Which projects do these files come from? { sha1: version } */
export const recognise = async hashes => hashes.length ? get(`${API}/version_files`, { json: { hashes, algorithm: 'sha1' } }) : {};

/** Newer files for the ones that are here: { sha1: version } */
export const updates = async (hashes, { game, loader }) => hashes.length ? get(`${API}/version_files/update`, { json: { hashes, algorithm: 'sha1', loaders: loader, game_versions: [game] } }) : {};

export const file = v => v.files.find(f => f.primary) || v.files[0];

/** Only downloads from places Modrinth itself allows for mod packs. */
export const trusted = url => { const u = new URL(url); return u.protocol === 'https:' && ['cdn.modrinth.com', 'github.com', 'raw.githubusercontent.com', 'gitlab.com'].includes(u.hostname); };
