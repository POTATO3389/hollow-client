import { marked } from 'marked';
import { h } from './dom.js';

const KEEP = new Set(['P', 'H1', 'H2', 'H3', 'H4', 'H5', 'H6', 'UL', 'OL', 'LI', 'PRE', 'CODE', 'STRONG', 'B', 'EM', 'I', 'DEL', 'S', 'HR', 'BR', 'BLOCKQUOTE', 'TABLE', 'THEAD', 'TBODY', 'TR', 'TH', 'TD', 'DETAILS', 'SUMMARY', 'KBD', 'SUB', 'SUP']);
const DROP = new Set(['SCRIPT', 'STYLE', 'IFRAME', 'OBJECT', 'EMBED', 'FORM', 'INPUT', 'BUTTON', 'SVG', 'MATH', 'TEMPLATE', 'NOSCRIPT', 'VIDEO', 'AUDIO', 'LINK', 'META']);

/**
 * Turns the text of a project page into elements. The text comes from strangers: it is read in a document that runs
 * nothing, and only plain formatting, links and pictures from Modrinth are carried over.
 */
export function markdown(text) {
	const doc = new DOMParser().parseFromString(marked.parse(String(text).slice(0, 200_000), { gfm: true, async: false }), 'text/html'), out = document.createDocumentFragment();
	const walk = (from, to) => {
		for (const n of from.childNodes) {
			if (n.nodeType === 3) { to.append(n.data); continue; }
			if (n.nodeType !== 1 || DROP.has(n.tagName.toUpperCase())) continue;
			const tag = n.tagName.toUpperCase();
			if (tag === 'IMG') {
				let u;
				try { u = new URL(n.getAttribute('src')); } catch { continue; }
				if (u.protocol === 'https:' && /^cdn(-raw)?\.modrinth\.com$/.test(u.hostname)) to.append(h('img', { src: u.href, alt: n.alt || '', loading: 'lazy' }));
				continue;
			}
			if (tag === 'A') {
				const href = n.getAttribute('href') || '', e = /^https?:\/\//i.test(href) ? h('a', { 'data-href': href }) : document.createElement('span');
				walk(n, e);
				if (e.childNodes.length) to.append(e);
				continue;
			}
			const e = KEEP.has(tag) ? document.createElement(tag) : /^(DIV|CENTER|SECTION|ARTICLE)$/.test(tag) ? document.createElement('div') : document.createElement('span');
			walk(n, e);
			if (e.childNodes.length || tag === 'HR' || tag === 'BR') to.append(e);
		}
	};
	walk(doc.body, out);
	return out;
}
