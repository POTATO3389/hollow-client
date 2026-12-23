import { cached } from './net.js';

const META = 'https://meta.fabricmc.net/v2/versions';

/** The Minecraft versions Fabric runs on. */
export async function games() {
	const list = await cached(`${META}/game`, { fresh: 3600, stale: 365 * 86400 });
	return new Set(list.map(g => g.version));
}

/** The newest stable loader for a version, or null when Fabric does not know the version. */
export async function loader(game) {
	const list = await cached(`${META}/loader/${encodeURIComponent(game)}`, { fresh: 6 * 3600, stale: 365 * 86400 }).catch(e => { if (e.status === 400 || e.status === 404) return []; throw e; });
	return (list.find(l => l.loader.stable) || list[0])?.loader.version || null;
}

/** Fabric's description, to be laid over the version of the game. */
export async function describe(game, version) {
	version ||= await loader(game);
	if (!version) throw new Error(`Fabric does not support Minecraft ${game}`);
	const d = await cached(`${META}/loader/${encodeURIComponent(game)}/${encodeURIComponent(version)}/profile/json`, { fresh: 30 * 86400, stale: 3650 * 86400 });
	return { ...d, loader: version };
}
