# MANIFEST-NOTES.md — Coordination du manifest VoiceMaude

Propriétaire : agent Android UI. Ce fichier consigne les ajouts UI au manifest
et la marche à suivre en cas de conflit avec les autres agents.

## État actuel (09/12/2026)

Le manifest complet a été écrit directement dans
`android/app/src/main/AndroidManifest.xml` (la copie de travail était vide,
aucun conflit à résoudre). Base : manifest amont Voracle, repris tel quel sauf
les points ci-dessous.

> **Divergence constatée le 09/12/2026 ~21h35 (chantier README +
> Manifeste) :** le fichier sur disque était **identique octet pour octet
> au manifest amont** (`diff` vide contre
> `~/workspace/voicemaude/upstream/android/app/src/main/AndroidManifest.xml`)
> — label `Voracle Public`, thème amont, aucune des additions `[UI]`
> ci-dessous. Les ajouts documentés ici avaient donc été perdus
> (probablement écrasés par une copie ultérieure de l'amont). Ils ont été
> **réappliqués le 09/12/2026** dans le même fichier, sans toucher au
> reste du contenu amont.
>
> **Package :** le manifest ne porte pas d'attribut `package` (AGP 8) —
> le package `com.joynix28.voicemaude` est déclaré via `namespace` /
> `applicationId` dans `android/app/build.gradle.kts` (vérifié). Les noms
> courts `.X` du manifest résolvent donc contre
> `com.joynix28.voicemaude`.

## Ajouts UI (lignes balisées `[UI]` dans le manifest)

| Ajout | Justification |
|---|---|
| `RECEIVE_BOOT_COMPLETED` | Remettre la notification de contrôle du micro virtuel après redémarrage. |
| `SYSTEM_ALERT_WINDOW` | Bouton flottant / contrôles par-dessus les autres applis. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Demander l'exemption batterie pour la conversion en arrière-plan. |
| `uses-feature microphone required=true` | L'appli n'a pas de sens sans micro. |
| `MainActivity` → `.MainActivity`, `launchMode="singleTop"` | Activity Kotlin Compose ; le fichier vit dans `ui/` mais déclare le package racine `com.joynix28.voicemaude` (même package que le moteur, pour les références `MainActivity.class` de ConversionService/VirtualMicControls) — d'où `.MainActivity` et non `.ui.MainActivity`. singleTop évite d'empiler une instance à chaque tap sur la notification de conversion. |
| `android:label="VoiceMaude"` | Nom affiché. |
| `android:theme="@style/Theme.VoiceMaude.Splash"` | Thème de lancement (splash) puis `Theme.VoiceMaude` via `postSplashScreenTheme`. |
| `BootReceiver` (`BOOT_COMPLETED`, `exported="false"`) | Resynchro Shizuku après redémarrage. **Déduit le 09/12/2026** des sources (MANIFEST-NOTES.md ne le déclarait pas explicitement) : `BootReceiver.java` (`com.joynix28.voicemaude`) commente « à déclarer dans le manifeste » et ne fait que ré-armer / notifier, jamais de conversion auto. `exported="false"` : BOOT_COMPLETED est envoyé par le système, aucun composant tiers ne doit déclencher ce receiver. |
| `FloatingButtonService` (`exported="false"`, `foregroundServiceType="microphone"`) | Bouton flottant + promotion FGS. **Déduit le 09/12/2026** de `FloatingButtonService.java` (`com.joynix28.voicemaude`) : `startForeground(NOTICE, …)` dans `onCreate()`, notification persistante partagée avec le micro virtuel (même ID 1), `foregroundServiceType="microphone"` comme ConversionService. Nécessite `SYSTEM_ALERT_WINDOW` (vérifié par `canShowOverlay()` avant tout démarrage). |

## Lignes amont conservées telles quelles (ne pas supprimer)

- `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`,
  `POST_NOTIFICATIONS`, `WAKE_LOCK`.
- `queries` → `com.dimowner.audiorecorder` (cible du micro virtuel).
- Provider `rikka.shizuku.ShizukuProvider` (`${applicationId}.shizuku`).
- Service `.VoracleAccessibilityService` + `BIND_ACCESSIBILITY_SERVICE` +
  meta-data `@xml/voracle_accessibility_service`.
- Receiver `.VirtualMicControls`.
- Service `.ConversionService` (`foregroundServiceType="microphone"`).

## En cas de conflit

Ne pas écraser le manifest. Écrire ici la modification proposée (ligne exacte
+ raison), et prévenir l'orchestrateur. L'agent UI fusionne ensuite.

## Points ouverts (non bloquants pour le build)

- **Classes moteur non re-packagées (à surveiller) :** `.ConversionService`
  et `.VoracleAccessibilityService` sont déclarés tels quels (consigne :
  ne pas écraser le reste du manifest amont), mais avec le namespace
  `com.joynix28.voicemaude` ils résolvent vers
  `com.joynix28.voicemaude.ConversionService` /
  `com.joynix28.voicemaude.VoracleAccessibilityService`, alors que ces
  classes vivent encore dans `com.fox3000foxy.voracle`
  (`android/app/src/main/java/com/fox3000foxy/voracle/`). Le manifest ne
  compilera / ne résoudra correctement qu'une fois le re-packaging fait
  (voir NOTES-UI.md § « Re-packaging moteur ») — ou en passant ces deux
  déclarations en noms pleinement qualifiés `com.fox3000foxy.voracle.*`
  si le re-packaging est abandonné. Ne pas corriger ici sans trancher ce
  point avec l'agent Code.
- Drawables `voracle_launcher` / `voracle_notification` conservés sous leur nom
  amont : ils existent dans `upstream/.../res/drawable` et doivent être copiés
  avec le reste de `res/`. Renommage cosmétique en `voicemaude_*` = suivi
  séparé (voir NOTES-UI.md).
- Les classes moteur Java doivent être re-packagées en
  `com.joynix28.voicemaude` pour que les noms `.ConversionService` etc.
  résolvent (voir NOTES-UI.md § « Re-packaging moteur »).
