// node build/setup/draw.cjs : draws the pictures of the installer again. Needs Playwright and ImageMagick.
const { chromium } = require('playwright'), { execFileSync } = require('child_process'), fs = require('fs'), path = require('path');
(async () => {
	const b = await chromium.launch();
	for (const what of ['in', 'out']) for (const scale of [1, 1.25, 1.5, 2]) {
		const p = await (await b.newContext({ viewport: { width: 600, height: 340 }, deviceScaleFactor: scale })).newPage(), png = path.join(__dirname, 't.png');
		await p.goto(`file://${path.join(__dirname, 'setup.html')}#${what}`);
		await p.evaluate(() => document.fonts.ready);
		await p.screenshot({ path: png });
		execFileSync('convert', [png, '-alpha', 'off', '-dither', 'FloydSteinberg', '-colors', '256', '-type', 'Palette', '-compress', 'None', `BMP3:${path.join(__dirname, `${what}-${scale * 100}.bmp`)}`]);
		fs.rmSync(png);
	}
	await b.close();
	const icons = path.join(__dirname, '..', '..', 'assets', 'icons');
	execFileSync('convert', [...[16, 20, 24, 32, 40, 48, 64, 128, 256].map(n => path.join(icons, `${n}.png`)), path.join(icons, 'icon.ico')]);
	// icns: a list of PNG files with a four-letter name for each size
	const parts = [['icp4', 16], ['icp5', 32], ['ic11', 32], ['ic12', 64], ['ic07', 128], ['ic08', 256], ['ic13', 256], ['ic09', 512], ['ic14', 512], ['ic10', 1024]].map(([type, n]) => { const d = fs.readFileSync(path.join(icons, `${n}.png`)), h = Buffer.alloc(8); h.write(type, 'latin1'); h.writeUInt32BE(d.length + 8, 4); return Buffer.concat([h, d]); });
	const all = Buffer.concat(parts), head = Buffer.alloc(8);
	head.write('icns', 'latin1'); head.writeUInt32BE(all.length + 8, 4);
	fs.writeFileSync(path.join(icons, 'icon.icns'), Buffer.concat([head, all]));
})();
