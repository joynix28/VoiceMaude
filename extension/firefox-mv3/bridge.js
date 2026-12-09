// Firefox : `browser.*` (style promesses) si présent, sinon `chrome.*`
// (BUILD-ZIPS.md §4.2.3).
const api = globalThis.browser ?? globalThis.chrome;

// The virtual device is always advertised. The engine is started only when
// a page explicitly requests the VoiceMaude device through getUserMedia().
const publish = () => window.postMessage({
    source: "voicemaude-extension",
    type: "settings",
    enabled: true,
    workletUrl: api.runtime.getURL("processor.js"),
}, "*");
window.addEventListener("message", (event) => {
	if (
		event.source === window &&
		event.data?.source === "voicemaude-page" &&
		event.data.type === "ready"
	)
		publish();
});
publish();

// Transport between the MAIN-world media hook and the extension coordinator.
const audioPorts = new Map();
window.addEventListener("message", (event) => {
	if (event.source !== window || event.data?.source !== "voicemaude-page") return;
	const { type, sessionId, samples } = event.data;
	if (type === "connect" && !audioPorts.has(sessionId)) {
		const port = api.runtime.connect({ name: "voicemaude-audio" });
		audioPorts.set(sessionId, port);
		port.onMessage.addListener((data) =>
			window.postMessage({ source: "voicemaude-bridge", sessionId, ...data }, "*"),
		);
		port.onDisconnect.addListener(() => {
			audioPorts.delete(sessionId);
			window.postMessage(
				{
					source: "voicemaude-bridge",
					sessionId,
					type: "error",
					error: "Engine disconnected",
				},
				"*",
			);
		});
		port.postMessage({ type: "subscribe" });
	} else if (type === "capture" && audioPorts.has(sessionId)) {
		audioPorts.get(sessionId).postMessage({ type: "capture", samples });
	} else if (type === "disconnect" && audioPorts.has(sessionId)) {
		audioPorts.get(sessionId).disconnect();
		audioPorts.delete(sessionId);
	}
});
