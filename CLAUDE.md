# CLAUDE.md — PatrimoinePlus

Guide de travail pour Claude Code dans ce dépôt. À lire en entier avant toute
modification. Le détail fonctionnel et technique est dans
[`doc/DEVELOPPEMENT.md`](doc/DEVELOPPEMENT.md) (référence) ; ce fichier dit
**comment travailler** ici et quelles règles ne se négocient pas.

---

## 1. Le projet en bref

PatrimoinePlus suit le **patrimoine et les dépenses de toute la famille** :
comptes courants, livrets, PEA et comptes-titres, biens immobiliers, objets de
collection, crédits. Deux applications partagent le même cœur Kotlin :

| Appli | Module | Rôle |
|---|---|---|
| Android | `:app` | saisie au quotidien, soldes, cours de bourse, verrou, sauvegardes ; **relais** de la synchronisation entre les PC |
| PC Windows | `:desktop` | tableau de bord grand écran, budget, objectifs, bilans, projection, recherche, rapprochement bancaire |

- **Aucun serveur, aucun compte, aucun cloud.** Les données restent sur les
  appareils et passent de l'un à l'autre par la **synchronisation Wi-Fi
  intégrée**, sur le réseau de la maison seulement (chiffrée, AES-GCM).
- Seules sorties vers internet : les **cours des titres** (Yahoo Finance, ISIN
  et symboles uniquement, jamais un montant) et la **recherche des mises à
  jour** (API publique GitHub, sans jeton).
- Propriétaire, développeur et utilisateur : **Mathieu** (usage familial).
- Dépôt : `https://github.com/Maubin76/PatrimoinePlus` (branche unique : `main`).
- Version courante : `patrimoineplus.version` dans `gradle.properties`
  (commune aux deux applis ; `patrimoineplus.versionCode` pour Android).

Documents de référence :

| Fichier | Contenu |
|---|---|
| `README.md` | **vitrine** du dépôt : présentation, captures, tableau des fonctionnalités Android / PC, installation |
| `doc/DEVELOPPEMENT.md` | documentation technique complète (construire, publier, architecture, modèle, synchro, écrans) |
| `doc/SPEC.md` | spécification d'origine (besoins, modèle de données) |
| `doc/PLAN_SYNCHRO.md` | conception détaillée de la synchronisation Wi-Fi |
| `doc/TESTS.md` | couverture des tests automatiques, classe par classe, avec les totaux |
| `doc/PLAN_DE_TESTS.md` | campagne de tests **manuels** (identifiants `A-xx`, `B-xx`, `C-xx`…) |
| `PRODUCT.md`, `DESIGN.md`, `.impeccable/` | contexte de conception (outil impeccable) ; `DESIGN.md` date d'avant la refonte « brume lumineuse » et n'est **pas à jour** |
| `doc/licenses/` | licences des ressources embarquées (police Urbanist, OFL) |

---

## 2. Règles absolues

Ces règles priment sur tout le reste. En cas de doute, demander.

### Langue
- **Tout en français** : réponses, plans, comptes rendus, commentaires de
  code, textes de l'interface, messages de commit, documentation.
- Textes de l'interface au **vouvoiement**, sans point final sur les titres,
  libellés et boutons.

### Sécurité et secrets
- Le projet **ne doit jamais apparaître sur Gitea**. Les propriétés
  `gitea.username` / `gitea.password` du `gradle.properties` global
  (`~/.gradle/gradle.properties`) ne doivent **jamais être affichées ni utilisées**.
- Le même fichier global contient la clé de signature Android
  (`patrimoineplus.keystore`, `patrimoineplus.keyAlias`,
  `patrimoineplus.keyPassword`) : **ne jamais afficher leurs valeurs**, ne
  jamais les copier dans le dépôt, un log ou un message.
- `local.properties` n'est jamais versionné.
- Les clés d'appairage Wi-Fi sont gardées **en clair** dans les réglages de
  chaque appareil : choix assumé (usage familial), ne pas « corriger ».

### Code extérieur
- « S'affranchir de tout code extérieur » : **pas de Syncthing**, pas de
  service tiers, pas de serveur. La synchronisation est faite maison
  (`core/data/link`, `core/data/sync`).
- Pas de nouvelle bibliothèque sans accord explicite. Plusieurs formats sont
  écrits à la main exprès : classeur Excel (`core/data/backup/xlsx`), PDF du
  bilan annuel, QR code, etc.
- Ne rien installer sur la machine sans le demander (préférer un gestionnaire
  de paquets ; Docker est disponible).

### Tests et machine de l'utilisateur
- **Pas d'émulateur Android** par défaut : s'arrêter à la compilation et aux
  tests JVM (Robolectric). Exception seulement sur demande explicite.
- **Pas de test de bout en bout à la souris** sur l'appli PC : ne jamais
  piloter la vraie fenêtre (« ça monopolise ma souris »). Tests sans fenêtre
  (`createComposeRule`, `ImageComposeScene`) et captures uniquement.
- Les tests réseau n'écoutent **que sur la boucle locale** (`127.0.0.1`) :
  aucune fenêtre du pare-feu Windows ne doit s'ouvrir.

### Git, push et publication
- **Ne jamais pousser sans demande explicite.** Ne jamais fusionner dans
  `main` sans accord.
- **Un push sur `main` publie une release** (voir § 9) : la CI incrémente la
  version et pousse un commit du bot `chore(version): X.Y [skip ci]`.
  Ensuite, toujours `git pull --ff-only` avant de reprendre.
- Pour pousser sur `main` **sans** déclencher la CI (documentation, fichier
  de travail), ajouter `[skip ci]` au titre du commit, et seulement si
  l'utilisateur le demande.
- Pas de `gh` sur la machine : l'utilisateur colle les journaux de CI.

---

## 3. Architecture

Package racine : `fr.maubin.patrimoineplus`. Quatre modules Gradle ; un module
n'utilise que ce dont il dépend, ce qui garantit les frontières :

```
:core     Kotlin pur (JVM 17), sans Android ni Compose — partagé par les deux applis
:ui       Compose Multiplatform (Android + JVM du PC) : thème, composants, icônes   → dépend de :core
:app      appli Android (Room, Hilt, WorkManager, DataStore)                       → :core, :ui
:desktop  appli PC Windows (Compose Desktop)                                       → :core, :ui
```

Jamais de dépendance de `:core` vers `:ui`, ni entre `:app` et `:desktop`.
Les **états des écrans** sont calculés par les mêmes fonctions de `:core` sur
le téléphone et le PC : les chiffres affichés sont identiques par
construction. Seule la mise en page diffère.

### `:core` — `core/src/main/kotlin/fr/maubin/patrimoineplus/`

| Dossier | Contenu |
|---|---|
| `domain/model/` | modèles : comptes (6 types), opérations à jambes, catégories, actifs, profils… |
| `domain/calc/` | calculs : `Ledger` (soldes, synthèses), `Portfolio` (PRU, plus-values), `Wealth` (patrimoine, parts détenues), `MoneyMath`, crédits, récurrences |
| `domain/rules/` | règles de saisie (`TransactionValidator`), verrou (`Safety.kt`) |
| `domain/format/` | formats français des montants, saisie des montants et décimaux |
| `ui/…` | **états des écrans** sans Compose : accueil, comptes, budget, objectifs, analyse, projection, recherche, assistant, tableau de bord du PC |
| `data/DataSet` | toutes les données en modèles du domaine |
| `data/backup/` | **fichier d'échange / sauvegarde** : classeur Excel (`BackupWorkbook.kt`, lecteur/écrivain maison dans `xlsx/`), ancien JSON, version du format (`kBackupVersion`) |
| `data/sync/` | empreintes, fusion élément par élément (`Merge.kt`, `SyncPlan.kt`), historique |
| `data/link/` | liaison Wi-Fi : chiffrement, découverte UDP, appairage QR, protocole, `PeerSync` |
| `data/market/` | cours : `YahooQuoteSource`, `QuoteFetch` |
| `data/update/` | mises à jour depuis GitHub (`Updates.kt`) |
| `data/bank/` | relevés CSV et rapprochement bancaire |
| `data/edit/` | `DataEditor` : logique de saisie partagée par les deux applis |
| `data/demo/` | données de démonstration |
| `src/testFixtures/` | aides de test partagées (fausse source de cours, réponses Yahoo enregistrées) |

### `:ui` — `ui/src/commonMain/kotlin/fr/maubin/patrimoineplus/ui/`

| Dossier | Contenu |
|---|---|
| `theme/` | `DeskTheme.kt` (palette « brume lumineuse », typo Urbanist, formes), `ColorTheme.kt` (couleurs des données), `ThemeMode`, couleurs des hausses/baisses |
| `components/` | `Tile`, `Mist.kt` (GhostPill, GhostButton, LemonButton, LemonPillButton, LemonDisc, DeltaPill, StatusChip, ProgressTrack, MoreMenu, MicroBars, **ArcGauge**), `Ground.kt` (`AppGround`, fond), `Backdrop.kt` (fond personnalisé), `Glass.kt`, `Logo.kt`, montants, courbes, barres, Sankey, `UpdateDialog`, `MergeConflictsDialog`… |
| `icons/` | `LineIcons` (icônes au trait, tracés SVG sur grille 24) et icônes de catégories |
| ressources | police `composeResources/font/urbanist.ttf` |

`ui/src/androidMain` et `ui/src/desktopMain` : quelques implémentations par plateforme.

### `:app` — `app/src/main/java/fr/maubin/patrimoineplus/`

| Dossier | Contenu |
|---|---|
| `MainActivity.kt`, `PatrimoineApplication.kt` | entrée de l'appli |
| `di/` | modules Hilt (horloge, base, réglages, source de cours) |
| `data/db/` | base **Room** (`PatrimoineDatabase`, version 10, schémas exportés dans `app/schemas`) |
| `data/repo/` | dépôts ; toute opération passe par `TransactionValidator` |
| `data/settings/` | réglages DataStore (`SettingsRepository`) |
| `data/link/`, `data/sync/` | synchro Wi-Fi côté téléphone (`WifiSyncer`, `WifiSyncWorker`, `SyncStore`) |
| `data/market/`, `data/backup/`, `data/update/` | cours, sauvegardes quotidiennes, installation des mises à jour |
| `ui/` | écrans Compose, ViewModels (`AppViewModel`…), `shell/AppFrame.kt` (pager + pilule de navigation), `PatrimoineApp.kt` |

### `:desktop` — `desktop/src/main/kotlin/fr/maubin/patrimoineplus/desktop/`

| Fichier / dossier | Contenu |
|---|---|
| `Main.kt` | fenêtre, zone de notification, barre de titre, sélecteurs de fichiers |
| `DesktopController.kt` | **chef d'orchestre** (~1 600 lignes) : navigation (`Navigation`, `Screen`, `SettingsSection`), réglages, panneaux, saisies, synchro, sauvegardes. Fichier le plus délicat : lire avant de modifier |
| `SingleInstance.kt`, `WindowFront.kt`, `WindowsStartup.kt`, `TitleBar.kt` | une seule instance (port 47799), premier plan, démarrage avec Windows, couleur de la barre de titre |
| `data/` | `DesktopConfig` (réglages `%APPDATA%\PatrimoinePlus\desktop.properties`), `Workspace` (fichier d'échange surveillé), `PeerService` (serveur de synchro), `PcBackup`, diagnostic réseau |
| `update/DesktopUpdater.kt` | mise à jour : zip décompressé à côté, script PowerShell de remplacement |
| `ui/App.kt` | coque : `Shell`, `TopBar`, `PageNav`, toasts |
| `ui/screens/` | pages : Dashboard, Goals, Search, Operations, Budget, Projection, Report, Devices, Settings (tuiles), compte… |
| `ui/panels/` | panneaux de saisie latéraux (opération, compte, catégorie, relevé, achat/vente, récurrence, thème…) |
| `ui/components/` | `Chrome.kt` (ChromeButton, ChromeTooltip, NavPills, PageHeader), mises en page |
| `ui/tour/` | visites guidées (`Tours.kt`, ancres `tourAnchor`) |

---

## 4. Règles du domaine (ne jamais enfreindre)

- **Aucun solde ni total stocké** : tout est recalculé par `domain` à partir
  des opérations.
- **Listes triées par nom** (`domain/calc/Ordering.kt` : `kNameOrder`,
  `inDisplayOrder`, `sortedByName`) : comptes par type puis nom, catégories,
  actifs, profils (affichage seulement), thèmes, lignes du budget, objectifs ;
  ordre manuel = ordres non nuls, « Trier par nom » les remet à 0. Ne jamais
  utiliser la liste des profils triée par nom pour une règle du « premier
  profil ».
- **Montants en centimes (`Long`)**, jamais en virgule flottante. Quantités et
  cours en **dix-millièmes** (`kQuantityScale`, `kPriceScale`). Arrondi
  commercial symétrique (`roundDiv`).
- **La date courante vient d'une `Clock` injectée**, jamais de
  `LocalDate.now()` dans la logique. Les tests utilisent `Clock.fixed(…)`.
- **Toute écriture passe par `TransactionValidator`** (dépôts du téléphone,
  `DataEditor` du PC). Mêmes règles des deux côtés.
- Opérations **à jambes** : dépense/revenu (1 jambe), virement (2 jambes de
  somme nulle, saisi une seule fois), ordre de bourse (1 jambe + 1 ordre),
  solde initial, achat/vente de bien (`linkedId`), mensualité de crédit (une
  seule opération depuis le format 5).
- **Part détenue** par profil (`owners`) : chaque vue (profil ou Famille,
  `kFamilyView`) applique les parts.
- Synchro : décision par **empreintes de contenu** (SHA-256 de la forme
  canonique), jamais par les dates (sauf premier échange sans version
  commune : `lastModified`). Un appareil **sans compte n'écrase jamais**
  l'autre. Un fichier illisible n'est jamais écrasé.
- Tests indépendants du fuseau horaire et de la langue système (la CI tourne
  en UTC et en anglais).

### Formats et compatibilité

- **Fichier d'échange** = classeur Excel (`core/data/backup`).
  `kBackupVersion` (actuellement **11**) dans `BackupFormat.kt` : à augmenter
  à chaque changement de format, avec lecture des formats antérieurs
  conservée. La CI lit cette constante pour écrire « Format d'échange : N »
  dans les notes de release ; les applis s'en servent pour exiger la mise à
  jour simultanée du téléphone et du PC. Un fichier d'un format plus récent
  est refusé (`newerFormat`), jamais réécrit.
- **Base Room** : changer le schéma = augmenter la version de
  `PatrimoineDatabase`, exporter le schéma (`app/schemas/<n>.json`, versionné)
  et prévoir la migration (automatique si possible) + son test.
- Ne jamais modifier les colonnes techniques repliées (identifiants) du classeur.

---

## 5. Conventions de code

Style maison, appliqué partout (Kotlin et scripts). Imiter le code voisin.

- **Indentation par tabulations** (largeur 4). Ne jamais réindenter en espaces.
- **Accolades sur leur propre ligne** pour les classes, fonctions et blocs
  `if`/`else`/`when` longs, au niveau de la déclaration.
- **Préfixes** :
  - constantes `k` (`kBackupVersion`, `kPillShape`) ;
  - variables locales `v` (`vResult`, `vColors`) ;
  - paramètres `in` (`inController`, `inOnClick`) ;
  - membres de classe `f` (`fSettings`, `fNavigation`).
- **Paramètres sur des lignes séparées** dès qu'il y en a plusieurs, noms et
  `:` alignés ; idem pour les déclarations consécutives (`=` alignés).
- **Un commentaire `/* … */` par classe et par fonction**, texte sur des
  lignes à part, sans étoile en début de ligne, listant chaque paramètre :

  ```kotlin
  /*
  	Part détenue d'un montant, arrondie au centime.
  	inCents   : montant entier, en centimes
  	inPercent : part détenue, de 0 à 100
  */
  fun shareOf(
  	inCents   : Long,
  	inPercent : Int
  ): Long =
  	if (inPercent == 100) inCents else roundDiv(inCents * inPercent, 100)
  ```
- **Commentaire de fin de ligne** sur chaque déclaration de variable ou
  propriété, aligné sur ses voisins :
  `val vSettings by inController.settings.collectAsState()	// réglages`.
- Commentaires et textes en français.
- Conséquence connue : un paramètre de méthode redéfinie
  (`onCreate(inSavedInstanceState)`) diffère du nom parent → alerte Kotlin
  sans effet, à ignorer.
- **Fins de ligne : CRLF** dans les fichiers du dépôt (`core.autocrlf=true`).
  Préserver les fins de ligne existantes d'un fichier modifié ; ne pas
  produire de diff « tout le fichier » pour une question de fins de ligne.

---

## 6. Interface : style « brume lumineuse »

Style unique, commun au téléphone et au PC, en clair ou en sombre (détail :
`doc/DEVELOPPEMENT.md` § Interface).

- **Neutres gris-bleu** : fond `#E0E6EB` (dégradé `#E6EBF0` → `#DCE2E8`),
  encre `#14171C`, texte secondaire `#636B77` ; sombre `#12161C` → `#0D1015`,
  panneaux `#181D24`.
- **Panneaux unis** (`Tile`, `FloatingSurface`, `BorderedCard`) : blanc en
  clair, filet encre 7 %, petite ombre neutre, **coins 16 dp**, cadres
  intérieurs 8 dp. **Grille de 4 dp** (marges 24, écarts 20).
- **Un seul accent : le jaune citron** (`kLemon #F8E24B`, nuit `#F2D838`) pour
  l'action principale (`LemonButton` « Nouvelle opération »,
  `LemonPillButton`, `LemonDisc`). Le reste en `GhostPill` / `GhostButton`.
- **Couleurs des données** (`ColorTheme.kt`) : bleu `#2F7FD9` (principale,
  immobilier), vert `#2A9149` (hausses, courant), orange `#E46E12` (épargne),
  rouge `#D8433B` (baisses), ciel `#2FA3DB` (bourse), or (collection), ardoise
  (crédits). Ordre des répartitions : orange, bleu, vert, ciel, rouge.
  Toujours doublées d'un libellé. Un thème personnalisé les remplace.
- **Police Urbanist**, graisses 400 à 600, chiffres tabulaires ; hiérarchie par
  taille et couleur.
- **Pas de** halo, verre, dégradé de teinte, lueur colorée, emoji, mini-barres
  décoratives sur les chiffres (passe « unslop » du 2026-11-06).
- Fond personnalisable par appareil (`Backdrop.kt` : teinte proposée, code
  libre, ou photo floutée et voilée), jamais dans le fichier d'échange.
- PC : coque `Shell` + `TopBar` + `PageNav` (position réglable haut/bas/
  gauche/droite), chaque page commence par `PageHeader`, réglages en
  **tuiles** (`SettingsSection`), visites guidées (`tourAnchor`).
- Téléphone : pager horizontal à 4 onglets, pilule de navigation flottante
  (`AppFrame.kt`), bouton citron de saisie.
- Logo « ombre longue » : carte bancaire crème inclinée, puce et ligne du
  numéro en creux, ombre plate à 45°, sur violet désaturé `#3C2E60`. Toutes
  les icônes (Android vectorielles, `desktop/src/main/resources/icone.png`,
  `desktop/icons/patrimoineplus.ico`, `doc/images/logo.png`) sont produites
  par `python ci/icone.py` ; `Logo.kt` dessine la même géométrie (garder
  les constantes identiques).

Avant de toucher à l'interface : vérifier sur **captures** (§ 8), jamais en
pilotant la fenêtre.

---

## 7. Commandes

Windows, shell Git Bash, JDK 21 (cible JVM 17). Toujours via le wrapper.

```sh
# Tests (tous sur la JVM, sans émulateur ni fenêtre)
./gradlew :core:test                      # module commun, Kotlin pur
./gradlew :desktop:test                   # appli PC (Compose sans fenêtre)
./gradlew :app:testDebugUnitTest          # appli Android (Robolectric)
./gradlew :core:test :desktop:test :app:testDebugUnitTest   # tout (ce que fait la CI)
./gradlew :desktop:test --tests "*SettingsTilesUiTest"      # une classe

# Compilation
./gradlew :desktop:compileKotlin          # vérification rapide du PC
./gradlew :app:assembleDebug              # APK debug : app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease            # APK R8 signé avec la clé de publication (si configurée)
./gradlew :desktop:packageZip             # desktop/build/distributions/PatrimoinePlus-<v>-windows.zip

# Captures
./gradlew :app:recordRoborazziDebug       # captures du téléphone → app/build/outputs/roborazzi/
./gradlew :app:recordRoborazziDebug --tests "*ScreenshotTest*"

# Divers
./gradlew :desktop:run                    # lance l'appli PC (seulement si l'utilisateur le demande)
PatrimoinePlus.exe --autotest             # autocontrôle du zip (utilisé par la CI)
PatrimoinePlus.exe --verifier <fichier>   # vérifie un fichier d'échange sans fenêtre
```

Lire les résultats des tests dans `*/build/test-results/**.xml` (comptes
`tests=` / `failures=` / `errors=`) plutôt que dans la sortie Gradle.

---

## 8. Tests et captures

Totaux à jour dans `doc/TESTS.md` (406 au 2026-11-06 : core 206, PC 115,
téléphone 85). **Toute nouvelle classe de test** = une ligne dans
`doc/TESTS.md` + mise à jour des totaux (en tête et par module).

- `core/src/test` : Kotlin pur, `Clock.fixed`, aides dans `core/src/testFixtures`.
- `app/src/test` : Robolectric + Roborazzi (`ScreenshotTest`, captures dans
  `app/build/outputs/roborazzi/`), base Room en mémoire, migrations.
- `desktop/src/test` :
  - interface avec `createComposeRule()` (`fCompose`), réglages jetables
    (`TemporaryFolder`), contrôleur de démonstration
    (`DesktopController(DesktopConfig(…), Workspace(kClock), null).apply { openDemo() }`) ;
  - captures hors écran avec `ImageComposeScene(width = 1440, height = 900, density = Density(1f))`
    → `desktop/build/captures-brume/` (`MistCapturesTest`, `BackdropUiTest`,
    `NavPositionUiTest`, `SettingsTilesUiTest`…) et
    `desktop/build/captures-desktop/` (`DesktopUiTest`, vitrine…) ;
  - réseau sur `127.0.0.1` seulement.
- Pour naviguer dans les réglages du PC en test :
  `vApp.show(Screen.SETTINGS)` puis `vApp.openSettings(SettingsSection.X)`
  (la grille de tuiles ne montre pas le contenu des rubriques).
- Les vitrines du README (`doc/images/vitrine-*.png`) sont produites par les
  tests de captures (`ShowcaseCapturesTest`, `ScreenshotTest`) puis copiées.

Montrer le résultat d'un changement visuel : générer les captures concernées
et les **regarder** (outil de lecture d'image) avant de conclure.

---

## 9. Git, commits et CI

### Branches
- Une seule branche permanente : **`main`**. Le travail important se fait sur
  une branche (`feat-…`, nom choisi avec l'utilisateur), fusionnée en avance
  rapide puis supprimée (locale et distante) **sur demande**.
- Les branches ne déclenchent pas la CI ; seul `main` (ou un lancement manuel).

### Commits
- Messages en **français, Conventional Commits** : `feat(desktop): …`,
  `fix(android): …`, `style(ui): …`, `docs: …`, `test: …`, `chore: …`.
  Portées usuelles : `core`, `ui`, `android`, `desktop`, `ci`, `doc`.
  Corps en liste à tirets si utile.
- Adresse de commit : toujours
  `git -c user.email=113935961+Maubin76@users.noreply.github.com commit …`.
- Indexer sans les fichiers de l'IDE :
  `git add -A -- . ':!.idea'` (les `.idea/*` modifiés restent hors commit).
- Ne pas committer : `build/`, `floorplan/` (carte locale, s'ignore elle-même),
  `brag-output*/` (exclu via `.git/info/exclude`), captures, fichiers temporaires.
- Préserver les fins de ligne (CRLF) des fichiers modifiés.

### CI (`.github/workflows/ci.yml`)
À chaque push sur `main` :
1. **tests** : JDK 21, `:core:test :app:testDebugUnitTest :desktop:test`, puis `:app:assembleDebug` ; rapports joints en cas d'échec ;
2. **version** : si le tag `vX.Y` existe déjà, +0.1 (et `versionCode` +1) commité par le bot `chore(version): X.Y [skip ci]` ;
3. **android** : APK release signé (secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`) ;
4. **desktop** : zip Windows + autocontrôle `--autotest` ;
5. **release** : release GitHub `vX.Y` (APK + zip), notes « Format d'échange : N » + commits.

Le job émulateur (`android-smoke`, `ci/release-smoke-android.sh`) est
**désactivé** (`if: false`) en attendant d'être corrigé.
Un commit dont le titre contient `[skip ci]` ne déclenche rien.
Après une release : `git pull --ff-only` sur `main`.

---

## 10. Documentation à tenir à jour

À chaque fonctionnalité ou changement visible :

| Quoi | Où |
|---|---|
| Nouvelle fonctionnalité utilisateur | ligne du tableau « Fonctionnalités » du `README.md` (colonnes Android / PC) ; le README reste une **vitrine** (pas de détail technique) |
| Détail technique, réglages, fichiers, formats | `doc/DEVELOPPEMENT.md` (section concernée) |
| Nouveaux tests | `doc/TESTS.md` (ligne + totaux) |
| Nouveau comportement à vérifier à la main | `doc/PLAN_DE_TESTS.md` (identifiant suivant, ex. `C-18am`, étape + résultat attendu) |
| Changement de format d'échange / de base | `kBackupVersion` ou version Room + DEVELOPPEMENT (format N, onglets) |

---

## 11. Méthode de travail attendue

- **Poser les questions qui changent la conception** (outil de question à
  choix) avant de développer une demande ambiguë ; sinon choisir une valeur
  par défaut raisonnable et la signaler.
- Gros chantier : proposer un découpage en paliers validés sur captures.
- Avant de conclure : compiler, lancer les suites concernées (toutes si le
  changement touche `:core` ou `:ui`), regarder les captures, mettre la doc à
  jour, puis commit (si demandé) et compte rendu **en français**, sobre, avec
  les chemins des captures et ce qui reste à faire.
- Signaler honnêtement un test rouge, une étape sautée ou un doute.
- Les fichiers de test modifiés par l'utilisateur sont **intentionnels** :
  ils décrivent souvent l'API attendue ; adapter le code à eux, pas l'inverse.

---

## 12. Pièges connus

- `DesktopController.kt` est énorme : modifier par petites touches, relire le
  voisinage (navigation, `whenDiscarded`, réglages `update(…)`).
- `ui/components/Ground.kt` et `Backdrop.kt` : `titleBarColors` dépend du fond
  (barre de titre du PC) ; `TitleBarTest` vérifie les couleurs exactes.
- `LaunchUiTest` mesure les écarts de l'animation de lancement : toucher aux
  `launchReveal` avec précaution.
- Les tests de captures écrivent dans `build/` : ne jamais les committer.
- Robolectric : captures du téléphone à `w360dp` / `xxhdpi` via `@Config(qualifiers = …)`.
- `kBackupVersion` est lu par la CI par une expression régulière
  (`const val kBackupVersion = N`) : garder cette forme exacte.
- La CI construit sous Linux et Windows : ne pas dépendre de chemins Windows
  dans le code partagé, ni de la langue ou du fuseau système.
- Reste à faire connu : voir `doc/DEVELOPPEMENT.md` § Reste à faire
  (`DESIGN.md` à réécrire, job émulateur de la CI).
