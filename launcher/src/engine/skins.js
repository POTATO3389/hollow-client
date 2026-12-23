import { cached, get } from './net.js';

/** The skin of a player as a data address, or null. */
export async function skin(uuid) {
	const id = String(uuid || '').replaceAll('-', '');
	if (!/^[0-9a-f]{32}$/i.test(id)) return null;
	return cached(`skin:${id}`, {
		fresh: 6 * 3600, stale: 90 * 86400,
		load: async () => {
			const p = await get(`https://sessionserver.mojang.com/session/minecraft/profile/${id}`, { tries: 1 });
			const t = JSON.parse(Buffer.from(p.properties.find(x => x.name === 'textures').value, 'base64').toString('utf8')).textures?.SKIN?.url;
			if (!t || !/^https?:\/\/textures\.minecraft\.net\//.test(t)) return null;
			const png = await get(t.replace(/^http:/, 'https:'), { as: 'buffer' });
			return `data:image/png;base64,${png.toString('base64')}`;
		},
	}).catch(() => null);
}
