// VoiceMaude — popup Firefox (MV2 et MV3, même fichier).
// Adaptation Firefox (BUILD-ZIPS.md §4.2.3) : `browser.*` (style promesses)
// si présent, sinon `chrome.*`. Les lectures `storage.local.get` en style
// callback de l'amont sont converties en promesses (les API `browser.*`
// n'acceptent pas de callback).
const api = globalThis.browser ?? globalThis.chrome;

const rnnoiseToggle = document.querySelector('#rnnoise');
api.storage.local.get({ rnnoise: false, rnnoisePost: true }).then(({ rnnoise, rnnoisePost }) => { rnnoiseToggle.checked = rnnoise; document.querySelector("#rnnoisePost").checked = rnnoisePost; });
document.querySelector("#rnnoisePost").addEventListener("change", event => api.storage.local.set({ rnnoisePost: event.target.checked }));
rnnoiseToggle.addEventListener('change', () => api.storage.local.set({ rnnoise: rnnoiseToggle.checked }));
const logs = document.querySelector("#logs");
async function refresh() {
	const { debugLog = [] } = await api.storage.local.get({ debugLog: [] });
	logs.textContent =
		debugLog.map((x) => JSON.stringify(x)).join("\n") || "Aucun diagnostic";
}
document.querySelector("#refresh").onclick = refresh;
document.querySelector("#copy").onclick = async () => {
	const { debugLog = [] } = await api.storage.local.get({ debugLog: [] });
	await navigator.clipboard.writeText(JSON.stringify(debugLog, null, 2));
};
document.querySelector("#clear").onclick = async () => {
	await api.storage.local.remove(["debugLog", "wasmDiagnostic", "wasmBoot"]);
	await refresh();
};
refresh();


const voiceSelector = document.querySelector("#voice");
fetch(api.runtime.getURL("wasm/assets/voices.json")).then(r=>r.json()).then(async catalog=>{
 for(const voice of catalog.voices) { if (voice.hidden) continue; voiceSelector.add(new Option(voice.name,voice.id)); }
 const {selectedVoice} = await api.storage.local.get({selectedVoice:"skye"});
 voiceSelector.value=selectedVoice;
 voiceSelector.onchange=()=>api.storage.local.set({selectedVoice:voiceSelector.value});
});
