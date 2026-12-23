import { contextBridge, ipcRenderer, webUtils } from 'electron';

contextBridge.exposeInMainWorld('hollow', {
	first: ipcRenderer.sendSync('first'),
	// { value, state } or { error: { message, code } }: an error thrown here would lose its code on the way over
	ask: (name, ...args) => ipcRenderer.invoke('call', name, args),
	on(fn) { ipcRenderer.on('event', (e, type, data) => fn(type, data)); },
	pathOf: file => webUtils.getPathForFile(file),
});
