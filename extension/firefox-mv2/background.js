// VoiceMaude — coordinateur Firefox (MV2 et MV3, même fichier).
//
// Adaptation Firefox (BUILD-ZIPS.md §4.2.1) : Firefox n'a pas chrome.offscreen
// (API absente, bug 1807830 fermé WONTFIX). La page d'arrière-plan Firefox a
// un DOM : elle héberge donc directement le worker WASM (wasm/wasm-worker.mjs),
// avec la logique reprise de offscreen.js côté Chromium. Le protocole de
// messages (port "voicemaude-audio", types capture / settings / probe / reset,
// relais vers les clients) est inchangé : seul l'hébergeur change.
// offscreen.html / offscreen.js ne sont donc PAS inclus dans les paquets Firefox.
//
// Espace de noms (BUILD-ZIPS.md §4.2.3) : `browser.*` (style promesses) si
// présent, sinon `chrome.*`.
//
// Cycle de vie : en MV2 la page est persistante (persistent: true), le moteur
// reste en mémoire pendant l'appel. En MV3 c'est une page d'évènement : elle
// doit rester en vie tant qu'un micro est connecté (ports ouverts) — à vérifier
// en conditions réelles (voir README.md, « Reste à tester »).
const api = globalThis.browser ?? globalThis.chrome;

// ─── Journal de diagnostic ──────────────────────────────────────────────
// Reprend le relais "diagnostics" de background.js Chromium : offscreen.js
// envoyait ses diagnostics par runtime.sendMessage, ce qui ne peut pas
// atteindre l'écouteur de la page d'arrière-plan elle-même — ici l'écriture
// en storage est directe.
let logChain = Promise.resolve();
function recordDiagnostic(entry) {
	logChain = logChain
		.then(async () => {
			const { debugLog = [] } = await api.storage.local.get({
				debugLog: [],
			});
			debugLog.push(entry);
			await api.storage.local.set({ debugLog: debugLog.slice(-100) });
		})
		.catch(() => {});
}
const diagnostic = (phase, details = {}) =>
	recordDiagnostic({ time: new Date().toISOString(), phase, ...details });

// ─── Hôte du worker WASM (logique reprise de offscreen.js) ──────────────
// Chrome extension messaging uses JSON serialization, so audio must be a plain array.
// A preallocated copy avoids the iterator/boxing overhead of Array.from().
const serializeAudio = (buffer) => {
    const samples = new Float32Array(buffer);
    const result = new Array(samples.length);
    for (let i = 0; i < samples.length; i++) result[i] = samples[i];
    return result;
};

diagnostic("background-start");
// Extension-owned background page: one persistent worker, multiple subscribers.
const worker = new Worker(api.runtime.getURL("wasm/wasm-worker.mjs"), {
	type: "module",
});
let ready = false;
let selectedVoice = "skye";
let rnnoiseEnabled = false;
let rnnoisePostEnabled = true;
let outputSamples = 0;
let outputPackets = 0;
let maxOutputPacket = 0;
let lastReport = performance.now();

// Envoie les réglages courants au worker (remplace le message
// { destination: "offscreen", type: "settings" } de la version Chromium).
function applySettingsToWorker() {
	worker.postMessage({ target: selectedVoice, rnnoise: rnnoiseEnabled, rnnoisePost: rnnoisePostEnabled });
}
// Réinitialise le moteur (remplace le message { destination: "offscreen", type: "reset" }).
function resetEngine() {
	worker.postMessage({ vc: true, steps: 2, target: selectedVoice, rnnoise: rnnoiseEnabled, rnnoisePost: rnnoisePostEnabled });
}
// Relais d'un paquet capturé vers le worker (remplace "capture" vers offscreen).
function handleCapture(samples) {
	if (!ready) return;
	const buffer = new Float32Array(samples).buffer;
	worker.postMessage(buffer, [buffer]);
}
// Répond "prêt" aux clients si le moteur l'est (remplace "probe" vers offscreen).
function handleProbe() {
	if (ready) forwardToClients({ type: "status", ready: true });
}

worker.onmessage = ({ data }) => {
	if (data instanceof ArrayBuffer) {
		outputSamples += data.byteLength / 4;
		outputPackets++;
        maxOutputPacket = Math.max(maxOutputPacket, data.byteLength / 4);
		if (performance.now() - lastReport > 3000) {
			diagnostic("worker-audio-count", { outputSamples, outputPackets, maxOutputPacket });
			lastReport = performance.now();
		}
	}
	if (data?.ready || data?.error || data?.phase || data?.reset)
		diagnostic("worker-message", data);
	else if (data?.rtf && data?.profile)
		diagnostic("inference-metrics", data);

	if (data?.consumed) return;
	if (data?.ready) {
		ready = true;
        diagnostic("ready-forward-attempt");
		resetEngine();
	}
	const payload =
		data instanceof ArrayBuffer
			? { type: "audio", samples: serializeAudio(data) }
			: data?.error
				? { type: "error", error: data.error }
				: { type: "status", ...data };
	forwardToClients(payload);
	if (data?.ready) diagnostic("ready-forward-success");
};
worker.onmessageerror = () => diagnostic("worker-message-error");
worker.onerror = (event) => {
	diagnostic("worker-error", {
		message: event.message,
		filename: event.filename,
		lineno: event.lineno,
	});
	forwardToClients({ type: "error", error: event.message });
};

// ─── Coordinateur (repris de background.js Chromium) ─────────────────────
// Do not initialize WASM at browser startup. The first virtual microphone
// subscription triggers the worker (created above at page load, but the
// engine only starts on first capture/settings) and subsequent clients share it.
const clients = new Map();
const debug = (phase, detail = {}) =>
	api.storage.local.get({ coordinatorLog: [] }).then(({ coordinatorLog }) => {
		coordinatorLog.push({ time: Date.now(), phase, ...detail });
		return api.storage.local.set({ coordinatorLog: coordinatorLog.slice(-60) });
	}).catch(() => {});
let owner = null;
let engineReady = false;
const waiters = new Set();

// Relais vers les clients connectés (remplace le relais
// { destination: "clients" } via runtime.sendMessage de la version Chromium).
function forwardToClients(payload) {
	if (payload?.ready) debug("ready-received", { clients: clients.size, waiters: waiters.size });
	if (payload?.type === "status" && payload.ready) {
		engineReady = true;
        syncSettings();
		debug("engine-ready", { waiters: waiters.size, clients: clients.size });
		for (const id of waiters)
			clients.get(id)?.postMessage({ type: "role", owner: owner === id });
		waiters.clear();
	}
	for (const port of clients.values()) {
		try {
			port.postMessage(payload);
		} catch {}
	}
}

function syncSettings() {
	applySettingsToWorker();
}

api.storage.local.get({ rnnoise: false, rnnoisePost: true, selectedVoice: "skye" }).then(({ rnnoise, rnnoisePost, selectedVoice: voice }) => {
	selectedVoice = voice;
	rnnoiseEnabled = rnnoise === true;
	rnnoisePostEnabled = rnnoisePost !== false;
}).catch(() => {});
api.storage.onChanged.addListener((changes, area) => {
    if (area !== "local" || (!changes.rnnoise && !changes.rnnoisePost && !changes.selectedVoice)) return;
    if (changes.selectedVoice) selectedVoice = changes.selectedVoice.newValue;
    if (changes.rnnoise) rnnoiseEnabled = changes.rnnoise.newValue === true;
    if (changes.rnnoisePost) rnnoisePostEnabled = changes.rnnoisePost.newValue !== false;
    syncSettings();
});
api.runtime.onConnect.addListener((port) => {
	if (port.name !== "voicemaude-audio") return;
	const id = `${port.sender?.tab?.id ?? "tab"}:${port.sender?.frameId ?? 0}:${Math.random()}`;
	clients.set(id, port);
	debug("connect", { id });
	port.onMessage.addListener(async (message) => {
		if (message.type === "subscribe") {
			debug("subscribe", { id });
			if (!owner) owner = id;
			// Pas de document offscreen sur Firefox : le worker est déjà
			// hébergé par cette page d'arrière-plan.
			syncSettings();
			// The background page may have restarted while the worker stayed alive.
			handleProbe();
			if (engineReady)
				port.postMessage({ type: "role", owner: owner === id });
			else waiters.add(id);
			debug("subscribed", { id, engineReady });
		} else if (message.type === "capture" && owner === id) {
			handleCapture(message.samples);
		}
	});
	port.onDisconnect.addListener(() => {
		debug("disconnect", { id, lastError: api.runtime.lastError?.message });
		clients.delete(id);
		waiters.delete(id);
		if (owner === id) {
			owner = clients.keys().next().value ?? null;
			if (owner) clients.get(owner)?.postMessage({ type: "role", owner: true });
		}
		if (!clients.size) resetEngine();
	});
});
