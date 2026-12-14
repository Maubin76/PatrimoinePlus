# PatrimoinePlus — documentation technique

Documentation de développement : construction, publication, architecture,
modèle de données, synchronisation et détail des écrans. La présentation de
l'application est dans le [README](../README.md).

Deux applications partagent le même cœur Kotlin : **Android** (`:app`) et
**PC Windows** (`:desktop`), avec l'interface commune `:ui` et le cœur `:core`.
Les données restent sur les appareils ; elles passent de l'un à l'autre par
la synchronisation Wi-Fi intégrée, sur le réseau de la maison seulement (le
téléphone sert de relais entre les PC). Seules sorties vers internet : les
cours des titres (Yahoo Finance) et la recherche des mises à jour (GitHub).

La spécification complète (besoins, modèle de données, plan des étapes) est
dans [`SPEC.md`](SPEC.md) ; la couverture des tests dans
[`TESTS.md`](TESTS.md) ; le plan de tests manuels dans
[`PLAN_DE_TESTS.md`](PLAN_DE_TESTS.md).

## Construire

```sh
./gradlew :app:assembleDebug        # APK : app/build/outputs/apk/debug/app-debug.apk
./gradlew :core:test                # tests du module commun (Kotlin pur)
./gradlew :desktop:run               # lance l'appli PC (Windows)
./gradlew :desktop:packageZip        # dossier portable zippé de l'appli PC
./gradlew :desktop:test             # tests de l'appli PC
./gradlew :app:testDebugUnitTest    # tests de l'appli Android (Robolectric)
./gradlew :app:assembleRelease      # APK optimisé (R8), signé avec la clé de publication :
                                    # app/build/outputs/apk/release/app-release.apk
```

## Publier une version

- **Automatique** : chaque push sur `main` aux tests verts publie une release
  GitHub (voir Intégration continue) ; la version augmente de 0.1 à chaque
  fois, commitée par la CI : faire `git pull` sur `main` avant la branche
  suivante.
- **Version** : `patrimoineplus.version` (ex. `1.0`) dans `gradle.properties`,
  commune aux deux applis (paquet Windows en `1.0.0`) ;
  `patrimoineplus.versionCode` augmente de 1 à chaque version Android publiée.
  Pour sauter un numéro (ex. `2.0`), le changer à la main : non encore
  publié, il sort tel quel.
- **Clé de signature** : un keystore hors du dépôt, décrit par trois lignes
  dans le `gradle.properties` de l'utilisateur (`~/.gradle`) ou dans
  `local.properties` (jamais versionnés) :
  `patrimoineplus.keystore` (chemin), `patrimoineplus.keyAlias`,
  `patrimoineplus.keyPassword`. Toujours la même clé : sinon Android refuse la
  mise à jour par-dessus. Sans clé (CI), l'APK release est signé avec la clé
  de debug.
- **Secrets GitHub** (Settings › Secrets and variables › Actions) pour la
  CI : `KEYSTORE_BASE64` (le keystore en base64), `KEY_ALIAS`,
  `KEY_PASSWORD` ; sans eux, la release échoue plutôt que de signer avec la
  clé de debug.
- **À la main** : `./gradlew :app:assembleRelease :desktop:packageZip` donne
  l'APK et `desktop/build/distributions/PatrimoinePlus-<version>-windows.zip`.
- **Notes de la release** : la CI les ouvre par « Format d'échange : N »
  (`kBackupVersion`), puis la liste des commits. Les applis lisent cette ligne
  pour savoir si la nouvelle version change le format (voir Mises à jour).

## Mises à jour

Au lancement (après le déverrouillage sur le téléphone), chaque appli lit la
dernière release du dépôt (`api.github.com/.../releases/latest`, public, sans
jeton : seule l'adresse IP est connue de GitHub, rien n'est envoyé). Si elle
est plus récente que la version installée, une fenêtre la propose : version
disponible et installée, taille du fichier, rappel de mettre à jour l'autre
appareil (appuyé si le format d'échange change), « Mettre à jour », « Plus
tard » (reposée au prochain lancement), « Ignorer cette version ». Le fichier
est téléchargé puis vérifié par son empreinte SHA-256 donnée par GitHub ; un
fichier altéré est refusé. Hors ligne, rien ne s'affiche.

- **Téléphone** : l'APK, téléchargé dans le cache, est confié à l'installeur
  d'Android (`PackageInstaller`). La première fois, Android demande
  d'autoriser PatrimoinePlus à installer des applis (« Autoriser depuis cette
  source ») ; l'installation reprend au retour dans l'appli. La première mise
  à jour faite depuis l'appli passe par l'écran « Installer » d'Android ; les
  suivantes se font sans lui sur Android 12 et plus (toujours avec sur
  Android 11). Seules les releases signées de la CI s'installent par-dessus
  (une version debug a une autre signature : refus). Pas de vérification
  automatique en debug ; « Vérifier maintenant » reste possible.
- **PC** : le zip est décompressé à côté du dossier de l'appli
  (`<dossier>.new`), puis un script PowerShell attend la fermeture de
  l'appli, met le nouveau dossier à la place de l'ancien (même nom), relance
  l'appli et supprime l'ancien ; en cas d'échec il remet l'ancien en place.
  Le script est lancé hors du dossier de l'appli et s'en détache d'abord :
  un processus dont le dossier courant est celui de l'appli (cas du
  double-clic) empêche Windows de le renommer. Un `<dossier>.new` resté après
  un échec est supprimé au lancement suivant, et la mise à jour reproposée.
  Seuls `PatrimoinePlus.exe`, `app` et `runtime` appartiennent à l'appli :
  tout ce que l'utilisateur a rangé à côté (par exemple un dossier `files`)
  passe dans la nouvelle version avant la suppression de l'ancienne, qui est
  gardée (`<dossier>.old-<instant>`) si un élément n'a pas pu passer.
  Réglages (`%APPDATA%\PatrimoinePlus`) et données (dossier des données) ne
  bougent pas. Si le dossier n'est pas modifiable (par exemple sous
  `Program Files`) ou si l'appli n'est pas lancée par `PatrimoinePlus.exe`,
  le zip est seulement téléchargé dans Téléchargements. Version installée :
  ressource `version.properties` générée à la construction.
- **Réglages › Mises à jour** (les deux applis) : « Vérifier au démarrage »
  (activé par défaut), version installée, « Vérifier maintenant » (propose
  aussi une version ignorée ; sinon « à jour » ou « injoignable »).
- Code : `core/.../data/update/Updates.kt` (release, versions, offre,
  téléchargement vérifié), `ui/.../components/UpdateDialog.kt` (fenêtre
  commune), `app/.../ui/update/UpdateViewModel.kt` et
  `app/.../data/update/ApkInstaller.kt`, `desktop/.../update/DesktopUpdater.kt`.

## Intégration continue

GitHub Actions (`.github/workflows/ci.yml`) : à chaque push sur `main`
seulement (les branches de travail ne la déclenchent pas ; lancement manuel
possible depuis l'onglet Actions), la CI installe le JDK 21, lance tous les
tests JVM (`:core:test`, `:app:testDebugUnitTest`, `:desktop:test`) puis
construit l'APK debug. En cas
d'échec, les rapports de tests sont joints à l'exécution (artefact
« rapports-tests », 14 jours). Tests verts : numéro de version (publié tel
quel si son tag `vX.Y` n'existe pas, sinon + 0.1 commité sur `main` par la
CI), APK signé (Linux), zip de l'appli PC (Windows), puis release GitHub
`vX.Y` avec les deux fichiers et la liste des commits depuis la précédente.
Versions release vérifiées avant toute publication, et à chaque lancement
manuel : l'**APK release** (réduit par R8) est construit, installé et lancé
sur un émulateur Android 14 ; `ci/release-smoke-android.sh` le pilote par son
arbre d'accessibilité (écran de connexion, assistant du premier lancement,
accueil, réglages) et échoue au moindre plantage. Le **zip de l'appli PC**
est décompressé et son `PatrimoinePlus.exe` lancé en autocontrôle
(`--autotest` : version embarquée, démonstration écrite en classeur puis
relue, tableau de bord calculé, dates en français, icône) sous Windows. La
release attend ces deux contrôles.
Les exécutions se suivent sans s'interrompre. Les tests ne dépendent ni du fuseau horaire ni de la
langue du système (vérifié en UTC et en anglais, comme sur la machine de CI).

## Socle technique

| Élément          | Choix                                                                    |
|------------------|--------------------------------------------------------------------------|
| Langage          | Kotlin (intégré à AGP 9), JVM 17                                         |
| Interface        | Jetpack Compose + Material 3, style « brume lumineuse », police Urbanist |
| Navigation       | `navigation-compose`, routes typées (`kotlinx.serialization`)             |
| Injection        | Hilt (KSP)                                                               |
| Asynchronisme    | Coroutines et Flow                                                       |
| Réglages         | DataStore Preferences (mode discret)                                     |
| Captures         | Roborazzi + Robolectric (rendu JVM, sans émulateur)                      |
| Base de données  | Room 2.8, schéma exporté (`app/schemas`)                                  |
| SDK              | minSdk 30, targetSdk 35, compileSdk 37                                   |
| Versions         | catalogue `gradle/libs.versions.toml`                                    |

`compileSdk` est à 37 parce que les bibliothèques AndroidX actuelles
(Compose 1.12, core-ktx 1.19) l'exigent ; cela ne change ni les appareils
compatibles (`minSdk`) ni le comportement à l'exécution (`targetSdk`).

## Architecture

Package racine : `fr.maubin.patrimoineplus`. Le projet est découpé en modules
Gradle ; un module ne peut utiliser que ce dont il dépend, ce qui garantit les
frontières :

```
:core   Kotlin pur sur la JVM, sans Android ni interface — partagé par les applis
        domain/        modèles, règles de saisie, calculs, formats d'affichage
        data/backup/   format de sauvegarde (classeur Excel, ancien JSON), rotation
        data/demo/     données de démonstration
        data/market/   analyse des cours, client Yahoo Finance
        data/sync/     synchronisation : empreintes, fusion, décision, historique
        data/link/     liaison Wi-Fi : chiffrement, découverte, appairage, protocole
        data/DataSet   toutes les données en modèles du domaine (base, fichier, démo)
        testFixtures/  aides de test partagées (fausse source de cours, réponses enregistrées)
        ui/            états des écrans (accueil, comptes, vue d'un compte, tableau
                       de bord du PC) et logique de saisie, sans Compose
:ui     interface commune, Compose Multiplatform compilé pour Android et pour la
        JVM du PC (dépend de :core)
        theme/         couleurs, typographie, PatrimoineTheme, ThemeMode, couleurs
                       des hausses et baisses ; police Urbanist en ressource
        components/    montants, courbes, barres, marques, sélecteur de mois, logo,
                       tuiles, fond de brume, composants de la brume (Mist.kt)
        icons/         icônes au trait et icônes de catégories
:app    appli Android (dépend de :core et :ui)
        data/          base Room (db), dépôts (repo), réglages DataStore (settings),
                       sauvegarde sur le téléphone, mise à jour des cours (market)
        di/            modules Hilt (horloge, base, réglages, source de cours)
        ui/            écrans Compose, ViewModels, navigation, feuilles de saisie
:desktop appli PC, Compose Multiplatform (dépend de :core et :ui)
        data/          réglages (%APPDATA%\PatrimoinePlus), espace de travail
        ui/            tableau de bord, vue d'un compte, panneaux de saisie
```

Le code commun garde ses noms de packages : passer d'un module à l'autre n'a
changé aucun import. Les états des écrans sont calculés par les mêmes
fonctions sur le téléphone et sur le PC : les chiffres affichés sont
identiques. Le thème et les composants graphiques sont écrits une seule fois
(`:ui`) ; seule la mise en page diffère : écrans et feuilles du bas sur le
téléphone, tableau de bord à tuiles et panneau latéral sur le PC.

Règles :

- aucun solde ni total stocké : tout est recalculé par `domain` à partir des
  opérations ;
- montants en centimes (`Long`), jamais en virgule flottante ;
- la date courante vient d'une `Clock` injectée, jamais de `LocalDate.now()`
  appelé directement dans la logique.

## Interface

Direction visuelle « brume lumineuse », commune au téléphone et au PC, d'après
une maquette de référence fournie le 2026-11-05, puis épurée le 2026-11-06
(passe « unslop » : neutres calmes, un seul accent, aucune décoration). Un seul
style, en clair ou en sombre.

- Thème (`:ui`, `theme/DeskTheme.kt`) : neutres gris-bleu (fond #E0E6EB,
  encre #14171C, texte secondaire #636B77 ; en sombre ardoise #0F1318 et
  encre #EDF0F4). Police **Urbanist** (OFL, ressource Compose du module
  `:ui`, licence dans `doc/licenses/`), chiffres tabulaires, graisses de 400
  à 600 : hiérarchie par la taille et la couleur. Les couleurs dynamiques
  Material You sont écartées.
- Fond (`ui/components/Ground.kt`) : un neutre, à peine plus clair en haut à
  gauche (simple variation de ton), sans tache de couleur.
- Panneaux (`Tile`, `FloatingSurface`, `BorderedCard`) : surface unie
  (blanche en clair, un cran au-dessus du fond en sombre), filet à l'encre
  à 7 %, ombre neutre courte en clair, coins de 16 dp ; cadres intérieurs
  de 8 dp pour les listes et les tableaux. Espacements sur une grille de
  4 dp (panneaux : 24 dp de marge, 20 dp entre eux).
- **Fond personnalisé** (Réglages › Apparence › Fond, PC et téléphone ;
  `ui/components/Backdrop.kt`) : propre à chaque appareil, jamais dans le
  fichier d'échange. Huit teintes proposées (la première, « Brume », est le
  fond par défaut ; les sept autres franches mais toutes à plus de 10:1 sous
  l'encre : pierre, sable, rose poudré, lavande, ciel, menthe, sauge), ou une couleur libre
  « #RRGGBB » avec une alerte sous 4,5:1. En sombre, la même teinte très
  foncée (luminosité 8,5 %, saturation plafonnée). Ou une **photo** : copiée
  à part (PC : `fond-ecran.img` dans le dossier des réglages ; téléphone :
  dossier privé de l'appli, choisie par le sélecteur de photos d'Android,
  sans autorisation), réduite à 1 600 pixels de côté, recadrée pour couvrir
  la fenêtre, floutée une fois pour toutes (petite image agrandie par
  étapes) puis voilée (blanc en clair, noir en sombre, la photo toujours
  assombrie en sombre). Deux curseurs, **Flou** et **Voile** (0 à 100,
  enregistrés au lâcher). La barre de titre du PC prend la couleur du haut
  du fond (couleur moyenne de la photo voilée). Réglages du PC :
  `background` (vide, code ou `photo`), `background_blur`,
  `background_veil`.
- Un seul accent dans la coque : le jaune citron, pour « Nouvelle opération »
  (`LemonButton`) et l'action principale d'un panneau ou d'une feuille
  (`LemonPillButton`, `LemonDisc` sur le téléphone). Pilules et boutons
  secondaires unis à filet (`GhostPill`, `GhostButton`) ; pages en pilules,
  page active en pilule blanche à filet.
- Données : un graphique principal par écran d'accueil (évolution du
  patrimoine, en courbe à la couleur principale) ; indicateurs en chiffres
  (libellé, valeur, variation et sa base de comparaison) ; répartition en
  jauge d'arc (`ArcGauge`, plusieurs teintes : une par type) ; dépenses en
  barre empilée (la plus grosse part à l'accent, les autres en tons
  neutres) ; parts, comptes et compteurs en texte discret ; variations en
  pastille verte ou rouge (`DeltaPill`) ; états en étiquette (`StatusChip`) ;
  menu « … » des panneaux (`MoreMenu`).
- Logo « ombre longue » (`ui/components/Logo.kt`, icônes Android, `icone.png`
  et `icons/patrimoineplus.ico` du PC, `doc/images/logo.png`) : trois aplats,
  carte bancaire crème `#F4F2EE` inclinée de 12°, puce et ligne du numéro en
  creux, ombre plate à 45° `#302749` jusqu'au bord, sur un violet désaturé
  `#3C2E60` (teinte de `#AFA4CE`, luminosité 28 %) ; sans dégradé, contour
  ni reflet. Toutes les icônes sont produites par `python ci/icone.py`
  (rendu par Edge sans fenêtre, sous Windows ; image de référence
  `doc/images/icone-ombre-longue.png` et `.svg`) ; `Logo.kt` dessine la même
  géométrie (constantes à garder identiques).
- Mouvement : survol par changement de surface, léger enfoncement au clic,
  nombres qui roulent ; plus de halo qui respire autour des visites
  guidées. Restent, à la demande de l'utilisateur, le flottement du schéma
  de l'écosystème et l'animation de l'assistant.
- Couleurs des données (`theme/ColorTheme.kt`) : bleu (principale,
  immobilier), vert (hausses, comptes courants), orange (épargne), rouge
  (baisses), bleu ciel (bourse), jaune d'or (collection), ardoise (crédits).
  Ordre des répartitions : orange, bleu, vert, bleu ciel, rouge — voisins
  séparés d'un ΔE OKLab ≥ 20 en vision normale et ≥ 19 en deutéranopie et
  protanopie (seule paire faible : bleu et vert en tritanopie, très rare) ;
  chaque teinte reste doublée d'un libellé ou d'un signe. Un thème
  personnalisé remplace ces couleurs.
- Accueil : total centré en très grand, variation du mois, pastille « Calculé
  au … », courbe d'évolution du patrimoine (12 mois au plus), répartition par
  type en niveaux de gris dont chaque ligne ouvre l'onglet Comptes (la liste des
  comptes n'est pas répétée sur l'accueil).
- Navigation : les quatre onglets sont les pages d'un pager horizontal (on
  glisse de l'un à l'autre) ; pilule flottante à icônes fines dont l'indicateur
  suit le doigt (`ui/shell/AppFrame.kt`) ; bouton rond noir de saisie au-dessus,
  sur Accueil et Comptes ; le retour système ramène à l'Accueil.
- Composants : `AmountText` (masqué en mode discret, chiffres qui roulent),
  `InfoPill`, `SectionHeader`, `BorderedCard`, `ProportionBar`, `EmptyState`,
  `ScreenScaffold`.
- Apparence : Système (suit le téléphone), Clair ou Sombre, au choix dans
  Réglages ; mémorisée en DataStore, les barres système suivent.
- Comptes : barre « Répartition » en tête de la liste (part de chaque compte
  dans le patrimoine, part détenue appliquée, comptes archivés encore valorisés
  compris, comptes à découvert exclus) ; chaque compte porte la pastille de sa
  teinte et sa part sous son montant. Même rampe de gris que les positions
  (`allocationColor`), les plus petits comptes au-delà du quatrième partageant
  la dernière teinte.
- **Ordre des listes** (téléphone et PC, `domain/calc/Ordering.kt`) :
  **alphabétique par défaut**, noms comparés à la française (accents et
  majuscules ignorés, `kNameOrder`) : comptes par type (Courant, Épargne,
  Bourse, Immobilier, Collection, Crédit) puis par nom, catégories par
  nature puis par nom, actifs et titres (positions, cours à saisir, choix
  d'un actif), profils (affichage seulement : le premier profil reste la vue
  et le membre par défaut), thèmes, lignes du budget (une ligne sans nom
  reste en bas) et objectifs globaux par nom. Les graphiques gardent leur
  tri par montant. Une liste **réorganisée à la main** (glisser-déposer sur
  le téléphone, « Réorganiser » ou flèches sur le PC) garde son ordre : un
  ordre non nul marque l'ordre manuel (réorganisation numérotée à partir de
  1, nouvel élément ajouté à la fin) ; tant que tous les ordres valent 0, la
  liste est alphabétique et un nouvel élément prend 0. **« Trier par nom »**
  (comptes : tableau de bord du PC et onglet Comptes du téléphone ;
  catégories : chaque nature) remet tous les ordres à 0. Format d'échange 11 :
  un fichier plus ancien est relu dans l'ordre alphabétique
  (`withAlphabeticalOrder`), et la base du téléphone passe en version 9 avec
  le même effet (`AlphabeticalOrder`) : les deux appareils convergent sans
  conflit.
- Comptes et catégories : listes réordonnables par glisser-déposer (actions
  « Monter » / « Descendre » pour TalkBack), création et modification en feuille
  du bas, archivage, suppression (simple, ou définitive avec double
  confirmation ; réaffectation des opérations pour une catégorie). Icônes de
  catégories au trait fin (`ui/icons/CategoryIcons.kt`).
- Vue d'un compte (`ui/account`) : page dédiée ouverte depuis l'onglet
  Comptes, adaptée au type du compte.
  - Courant : mois par flèches (sélecteur en touchant le mois), synthèse
    (ouverture, entrées, dépenses, épargne, clôture), dépenses par catégorie,
    courbe du solde sur 12 mois, opérations par jour avec « À venir » en tête.
  - Épargne : vue globale depuis l'ouverture, sans navigation par mois ; solde
    du jour et ce qui l'a constitué (solde initial, versements nets, intérêts
    et revenus), courbe du solde, relevés, opérations groupées par mois.
  - Bourse : vue globale ; valeur et plus-values, courbe de la **valeur**
    (espèces et positions au dernier cours connu) au-dessus des positions,
    puis opérations groupées par mois. Les positions s'ouvrent sur une barre
    de répartition des titres (espèces exclues) en quatre gris au plus, les
    plus petits titres partageant le dernier ; chaque ligne porte sa pastille,
    sa valeur et sa part.
  - Partout : sélection multiple par appui long et suppression confirmée.
- Saisie (`ui/entry`) : feuille du bas ouverte par le bouton « + » (onglets
  Accueil et Comptes, vue d'un compte) ; dépense ou revenu, montant sans
  signe, compte (dernier utilisé par défaut), libellé obligatoire avec
  suggestions qui reprennent la dernière catégorie, catégorie, date, notes.
- Virements, épargne, bourse : la saisie a quatre modes (Dépense, Revenu,
  Virement en une seule saisie, Ordre de bourse avec montant calculé en
  direct). Un livret affiche ses relevés et l'écart au solde calculé, avec la
  création de l'opération Intérêts. Un compte Bourse affiche sa valeur, ses
  plus-values latente et réalisée, ses positions (quantité, PRU, cours,
  plus-value), la mise à jour groupée des cours et ses positions initiales.
- Premier lancement : assistant qui propose comptes (avec solde du jour) et
  catégories ; réapparaît après « Tout effacer » (debug).
- Mode discret : l'œil de la barre du haut ou le réglage masque tous les
  montants ; mémorisé en DataStore.
- Icône « ombre longue » : carte bancaire crème inclinée, puce et ligne du
  numéro en creux, ombre à 45° sur violet désaturé (`res/drawable/ic_launcher_*.xml`,
  vectorielle, produite par `ci/icone.py`, carte dans le cercle central de
  66 %) ; version monochrome (carte seule, détails évidés) pour les icônes à
  thème d'Android 13 et plus. Dans l'appli, le logo (`ui/components/Logo.kt`,
  partagé avec le PC) est le même en clair et en sombre.
- Contexte de conception : `PRODUCT.md`, `DESIGN.md` et `.impeccable/`.

Captures de relecture : `./gradlew :app:recordRoborazziDebug` écrit les PNG
dans `app/build/outputs/roborazzi/`.

## Modèle de données

Détail complet : [`doc/SPEC.md` § 2](SPEC.md#2-modèle-de-données).

- **Base Room** (`data/db`), seule source de données, schéma exporté dans
  `app/schemas` (version 9 ; migrations automatiques de version en version,
  la 8 → 9 remettant les ordres des comptes et des catégories à zéro). Tables : `account`, `category`, `asset`, `txn`
  (opérations), `posting` (jambes), `trade` (ordres), `account_statement`
  (relevés), `asset_price` (cours), `recurrence` (opérations récurrentes),
  `loan` (crédits). Aucun solde ni total stocké.
- **Comptes** créés dans l'application, six types : Courant, Épargne, Bourse,
  deux comptes de biens, **Immobilier** et **Collection** (objets de
  collection), et **Crédit** (solde négatif : capital restant dû, déduit du
  patrimoine) ; établissement facultatif ; **propriétaires** : la part de
  chaque profil (50 et 50 pour un compte joint du couple).
- **Profils** (membres de la famille, un seul fichier d'échange pour tous) :
  chaque profil voit ses comptes à sa part ; la vue **Famille** rassemble
  tous les comptes, chacun pour le total des parts de la famille. Sur le PC,
  sélecteur de vue en haut (à partir de deux profils), section Profils des
  réglages (ajout, renommage, retrait après un récapitulatif à confirmer :
  ses comptes seuls supprimés avec leurs opérations, sa part des comptes
  partagés retirée), budget et objectifs propres à chaque vue. Sur le téléphone,
  même sélecteur dans la barre de l'accueil et des comptes, vue mémorisée
  sur le téléphone, section Profils des réglages, une part par profil dans
  la fiche d'un compte (un crédit créé sur le téléphone va au premier
  profil ; ses parts se règlent ensuite dans sa fiche). Données d'avant les
  profils : un profil « Moi » pour la part détenue. Fichier d'échange au
  format 6 (onglet Profils, colonnes Propriétaires et Parts) : les deux
  applis doivent être à jour.
- **Opérations récurrentes** : dépense, revenu ou virement répété chaque
  mois, trimestre ou année, à partir d'une première échéance (fin
  facultative ; un 31 devient le dernier jour des mois plus courts). Chaque
  échéance arrivée crée l'opération **toute seule** : au lancement de
  l'appli et au retour au premier plan (téléphone), à l'ouverture et au
  changement de jour (PC), après un import ou une synchronisation, et dès
  l'enregistrement pour les échéances déjà passées. L'opération créée a un
  identifiant tiré de la récurrence et de sa date, et des horodatages tirés
  de sa date : créée sur le téléphone et sur le PC, elle n'en fait qu'une ;
  la récurrence retient sa dernière échéance créée, si bien qu'une opération
  supprimée n'est pas recréée. Saisie : « Répéter » dans la saisie d'une
  opération, ou section « Opérations récurrentes » (onglet Comptes du
  téléphone, écran Opérations du PC, sous la saisie rapide). La liste est
  **rangée par sections** (`ui/planning/RecurrenceSections.kt`), dans cet
  ordre : Logement, Abonnements, Assurances, Virements, Autres (sections
  vides masquées), puis par libellé. Rangement automatique : virement →
  Virements ; catégorie ou libellé « Assurance… » ou « Mutuelle… » →
  Assurances ; catégorie « Logement… » ou libellé « Loyer… » → Logement ;
  catégorie ou libellé « Abonnement… » → Abonnements ; sinon Autres. Le
  choix **« Section »** de la saisie (« Automatique : … » par défaut) range
  une récurrence ailleurs ; gardé dans le fichier d'échange (format 11,
  colonne Section de l'onglet Récurrences, vide = automatique) et dans la
  base du téléphone (version 10).
- **Crédits** : un compte Crédit créé avec son tableau d'amortissement
  (montant, taux nominal, durée, première mensualité, assurance mensuelle,
  compte payeur, catégorie des intérêts, « Crédit » créée si besoin) ;
  mensualité constante, intérêts sur le capital restant, dernière mensualité
  qui solde. Les mensualités déjà passées sont tenues pour payées : le compte
  part du capital restant dû du jour. Chaque mensualité suivante crée à sa
  date **une seule opération** (format 5) : le compte payeur est débité du
  total, le compte Crédit crédité du capital, et l'écart (intérêts et
  assurance) est une dépense de la catégorie du crédit. Les mensualités
  créées avant, en deux opérations (virement du capital, dépense des
  intérêts), sont fusionnées automatiquement, avec les mêmes montants, sur
  le téléphone comme sur le PC. Saisie à la main : mode **« Crédit »** de la
  saisie d'une opération (crédit, compte payeur, montant payé, dont capital
  ; la mensualité du mois est proposée ; capital vide : remboursement
  anticipé, tout en capital). Un crédit peut être lié au **bien qu'il
  finance** (achat d'un compte Immobilier ou Collection) : la page du crédit
  et celle du bien montrent sa **valeur nette** (prix d'achat moins capital
  restant dû des crédits liés, à 100 %) ; le lien disparaît si l'achat est
  supprimé. Tableau de bord, accueil et onglet Comptes sont **en net** : un
  compte de biens vaut son prix d'achat moins le capital restant dû des
  crédits liés à ses biens (valeur, part et répartition) ; un crédit
  s'affiche **en positif** (somme due), avec le compte dont il est déduit ;
  un crédit sans bien reste « à déduire » sous la répartition. Patrimoine
  net en grand, avec le brut (hors crédits) et les crédits. La courbe du
  patrimoine part du début du suivi, pas de la date d'achat ancienne d'un
  bien déjà possédé. Page du compte : capital
  restant dû, mensualité, intérêts restants, bien financé, tableau
  d'amortissement (PC) ou prochaines mensualités (téléphone). Dans le
  budget, le groupe Charges fixes compte le capital remboursé (ligne
  « Capital remboursé ») et les intérêts (catégorie du crédit).
- **Opérations à jambes** : dépense ou revenu (1 jambe), virement (2 jambes de
  somme nulle), ordre de bourse (1 jambe + 1 ordre), solde initial, **achat
  d'un bien** (jambe du compte de biens, et du compte payeur s'il a été payé
  depuis un compte) et **vente d'un bien** (liée à son achat par `linkedId` :
  sortie au prix d'achat, prix de vente versé sur un compte ou non).
- **Comptes de biens** : pas un vrai compte en banque ; ils ne reçoivent que
  des achats et des ventes de biens et valent le **prix d'achat des biens
  détenus** (part détenue appliquée au patrimoine). Un achat payé depuis un
  compte ne change pas le patrimoine ; une vente y fait apparaître la plus-
  ou moins-value. Saisie sur le téléphone (vue du compte : « Ajouter »,
  « Vendre ») comme sur le PC (page du compte, panneaux d'achat et de vente).
  Les projections les gardent stables ; l'analyse des dépenses les ignore.
- **Montants** en centimes ; quantités et cours en dix-millièmes.
- **Dépôts** (`data/repo`) : toute opération passe par `TransactionValidator`
  avant d'atteindre la base ; suppression d'un compte (simple, archivage ou
  définitive), réaffectation d'une catégorie avant suppression.
- **Domaine** (`domain/calc`) : `Ledger` (soldes, synthèse mensuelle,
  synthèse par catégorie), `Portfolio` (PRU, positions, plus-values),
  `Wealth` (valeur des comptes, patrimoine avec part détenue, séries, écart de
  relevé).
- **Démonstration** (`data/demo`) : six mois de données fictives, chargeables
  depuis les Réglages en version debug seulement.

## Sauvegarde

La sauvegarde cloud Android est désactivée (`allowBackup=false`, et toutes les
données sont exclues de `cloud-backup` pour Android 12 et plus). Le transfert
direct entre téléphones reste possible.

- **Sauvegarde automatique** : chaque jour, un classeur Excel
  `patrimoineplus-AAAA-MM-JJ.xlsx` est écrit dans `Documents/PatrimoinePlus`
  (stockage partagé du téléphone, par MediaStore, sans autorisation) ; les
  **3 plus récents** sont conservés. Tâche de fond WorkManager quotidienne,
  avec rattrapage au démarrage si celle du jour manque ; une base sans compte
  n'est jamais sauvegardée (elle évincerait de bonnes sauvegardes). Bouton
  « Sauvegarder maintenant » dans Réglages › Données (remplace celle du jour).
  Fichiers **non chiffrés**, lisibles par toute appli ayant accès aux fichiers.
- **Classeur** (`data/backup/BackupWorkbook.kt`, écrit et lu sans
  bibliothèque par `data/backup/xlsx/`) : un onglet par type de compte
  (Courant, Épargne, Bourse, Immobilier, Collection, Crédit : une ligne par
  mouvement sur un compte, ordres
  de bourse détaillés), puis Comptes, Catégories, Actifs, Cours, Relevés,
  Récurrences, Crédits (avec le bien financé) et Fichier (signature,
  version ; format 5 : nature « Mensualité »). Un
  classeur plus ancien, sans les derniers onglets, reste lisible. En-têtes figés et filtrables, dates et
  montants en vrais nombres, négatifs en rouge. Les identifiants sont dans des
  colonnes techniques repliées : ils rendent la restauration exacte. Un
  virement entre deux types de comptes figure sur les deux onglets et n'est
  relu qu'une fois.
- **Import** (Réglages › Données) : un classeur (même réenregistré par un
  tableur) ou un ancien export JSON, reconnu à son contenu. Le fichier est
  entièrement vérifié avant toute écriture (signature, version, valeurs,
  identifiants, références, règles de saisie rejouées dans l'ordre
  chronologique) ; un résumé est affiché, puis, après confirmation, toutes
  les données sont remplacées en une seule transaction (tout ou rien).
- **Limite Android** : après une désinstallation, l'appli ne peut plus
  supprimer les fichiers qu'elle avait créés ; la rotation ne s'applique
  qu'aux fichiers créés depuis la réinstallation (l'import, lui, passe par le
  sélecteur de fichiers et reste possible).

## Appli PC (branche `desktop`)

Appli Windows en Compose Multiplatform (`:desktop`), même identité noir et
blanc que le téléphone, mais pensée pour un grand écran : un **tableau de
bord** de pilotage plutôt qu'une suite d'écrans.

- **Installation** : `./gradlew :desktop:packageZip` produit
  `desktop/build/distributions/PatrimoinePlus-<version>-windows.zip` (≈ 70 Mo) :
  à dézipper n'importe où, puis lancer `PatrimoinePlus.exe` (Java inclus, sans
  installation ni droits administrateur). Non signé : Windows peut afficher un
  avertissement au premier lancement (« Informations complémentaires ›
  Exécuter quand même »). En développement : `./gradlew :desktop:run`.
- **Écran d'accueil** : choisir le dossier des données du PC, ou
  **essayer avec la démonstration** (données fictives en mémoire, modifiables,
  jamais enregistrées). Le choix est mémorisé et rouvert au lancement suivant.
- **Tableau de bord** (Accueil et Comptes réunis) : patrimoine et variation du
  mois, variation sur douze mois, entrées et dépenses du mois, épargne du mois ;
  évolution du patrimoine et répartition par type ; **une tuile par compte**
  (valeur, variation, petite courbe sur douze mois et aperçu selon le type :
  dépenses du mois et principales catégories, intérêts de l'année et dernier
  relevé, plus-value latente et principales positions), qui ouvre le compte
  d'un clic ; « Réorganiser » pour changer l'ordre des tuiles ; dépenses du
  mois par catégorie ; dernières opérations (un clic pour les modifier) ;
  comptes archivés repliés.
- **Vue d'un compte**, en tuiles : chiffres clés, courbe, dépenses par
  catégorie (Courant, mois par mois) ou répartition des titres et tableau des
  positions (Bourse), relevés, opérations.
- **Saisie** (panneau latéral à droite ; Échap ferme, Entrée dans un champ
  enregistre ; Ctrl+N ou « Nouvelle opération ») : opérations (dépense,
  remboursement, revenu, virement, ordre avec nouvel actif), comptes (solde
  initial, archivage, suppression simple ou définitive confirmée), catégories
  (icône, suppression avec réaffectation), relevés, cours saisis à la main,
  positions initiales, fiche d'un actif. Mêmes contrôles et mêmes règles que
  le téléphone (`:core` : `DataEditor`, logique de saisie partagée).
- **Coque du PC** : grand cadre arrondi posé sur la brume ; barre du haut
  avec le logo, les pages en pilules au centre (page active en pilule
  blanche avec son nom, autres en ronds de verre, nom en info-bulle), puis
  recherche (Ctrl+F), mode discret, bascule clair / sombre et vue (profil ou
  famille). Réglages › Apparence › **Barre de navigation** (PC seulement,
  réglage `nav_position`) : Haut (défaut), Bas (rangée centrée sous le
  contenu, info-bulles au-dessus), Gauche ou Droite (colonne d'icônes
  centrée le long du contenu, nom en info-bulle vers le contenu ; à droite,
  masquée tant qu'un panneau de saisie est ouvert) ; logo, recherche, œil,
  apparence et vue restent toujours en haut. Chaque page commence par une ligne de titre (`PageHeader`) :
  grand titre léger, ligne d'état (source, dernier enregistrement,
  synchronisation), actions en pilules, bouton jaune « Nouvelle opération »
  (Ctrl+N). Messages et alertes en pastille flottante sous la barre.
- **Réglages du PC en tuiles** (`ui/screens/Settings.kt`) : la page s'ouvre
  sur une grille de neuf tuiles, trois par rangée (Données, Apparence,
  Synchronisation, Confidentialité, Profils, Tutoriels, Assistant, Mises à
  jour, Catégories), chacune avec son icône et le résumé de son état (source,
  « Clair · barre en haut · fond sable », nombre de profils, tutoriels vus,
  version…). Un clic ouvre la rubrique (`SettingsSection`, gardée dans
  `Navigation.section` ; `openSettings`) ; « Tous les réglages » (`back`) ou
  la pilule Réglages reviennent à la grille. Rubriques limitées à 920 dp de
  large, sauf les catégories.
- **Réglages › Catégories** (`ui/screens/Categories.kt`) : les catégories de
  dépense sont rangées dans les **groupes du budget**, une boîte par groupe
  (Charges fixes, Vie courante, Plaisirs, Projets et occasions, Imprévus /
  Divers), trois par rangée, une tuile par catégorie (icône, nom, nombre
  d'opérations), par nom dans chaque boîte ; **glisser une tuile** dans une
  autre boîte change son groupe (glisser-déposer fait maison :
  `detectDragGestures`, boîte d'arrivée repérée par sa place à l'écran,
  mise en avant au survol ; `setBudgetDomain`, comme le menu de la page
  Budget ; revenir au groupe tiré du nom retire le choix). Un clic ouvre la
  catégorie : nom, icône, et pour une dépense **« Groupe du budget »**
  (« D'après son nom (…) » ou un groupe). Les revenus forment la sixième
  boîte, dans leur ordre (flèches). Les groupes eux-mêmes sont fixes.
- **Thèmes personnalisés** (Réglages › Apparence › Couleurs des données, PC et
  téléphone) : « Créer un thème », un nom et cinq couleurs en hexadécimal
  (#RRGGBB, ou #RGB), qui remplacent celles de la brume, une par rôle : principale (chiffre mis en
  avant, immobilier), hausses et entrées (courant), investissements
  (épargne), baisses et sorties (bourse), secondaire (collection) ; pastille
  et alerte si une couleur est peu lisible sur le fond clair ou sombre
  (contraste < 3:1), aperçu en direct. Les thèmes voyagent dans le fichier
  d'échange (format 7, onglet Thèmes ; base du téléphone v7) ; le thème
  choisi reste propre à chaque appareil. Supprimer le thème choisi, ou
  « Revenir aux couleurs de la brume », ramène à la palette d'origine.
- **Assistant** (PC, flottant en bas à droite ; Réglages › Assistant) :
  petit être blanc et mat aux angles très doux (168 dp), légère lueur
  blanche, grands yeux d'encre brillants qui suivent le pointeur, joues
  roses. Très vivant et élastique : respiration, clignements ; au repos il
  penche la tête, se dandine (surtout content), s'étire, fait un petit saut
  (prise d'élan, envol étiré, atterrissage en gelée) ou regarde autour de
  lui ; sans mouvement du pointeur il somnole et se réveille en sursaut ;
  survolé, il se redresse ; cliqué, il s'écrase et tremble (étourdi après
  plusieurs clics) ; yeux fermés en mode discret. Il s'efface quand le panneau de
  saisie est ouvert, et les écrans laissent de la place en bas pour que
  leur contenu remonte au-dessus de lui. Son humeur résume
  le mois en cours de la vue affichée : inquiet dès qu'un thème du budget
  est dépassé, qu'un objectif est en retard ou que le patrimoine baisse ;
  content si le patrimoine monte, qu'un objectif est atteint ou que le
  budget est tenu (`core/.../ui/assistant/Assistant.kt`). Sa bulle de BD (survol
  ou clic, au-dessus de lui ; trait d'encre, pointe vers lui, apparition
  en « pop ») dit, en phrases naturelles et sans chiffres, ce qui va ou pas
  ce mois-ci, puis propose de petits liens vers les pages concernées ; elle
  ne s'ouvre d'elle-même que pour un problème, une fois par jour au plus
  pour un même message. Après un conflit, des modifications à enregistrer
  ou une nouvelle version, il regarde un instant la fenêtre ouverte au
  centre. Réactions : hochement à
  l'enregistrement, sursaut et bulle ouverte d'elle-même sur un conflit, un
  fichier illisible ou une écriture impossible, regard vers le haut à une
  nouvelle version, joie à un objectif atteint. Il guide aussi les visites
  guidées (dans leur bulle, il regarde l'élément présenté et hoche la tête à
  chaque étape) et accompagne les écrans vides (aucun compte, aucune
  opération, aucun objectif, budget vide, analyse sans historique, recherche
  sans résultat) avec l'action utile. Mode calme : les yeux seulement. Nom
  provisoire : « Assistant ».
- **Lancement du PC** : fond seul pendant 0,15 s, puis les éléments
  arrivent l'un après l'autre en fondu et glissement (cadre, barre du
  haut, écran ; sur l'écran d'accueil : logo, titre, texte, boutons), 0,9 s
  en tout (`ui/Launch.kt`) ; la visite guidée attend la fin.
- **Premier plan au lancement** (PC) : la fenêtre s'ouvre agrandie (toute
  la place de l'écran, barre de titre et barre des tâches visibles ;
  1440 × 900 une fois restaurée), devant les autres, avec le focus, même lancée depuis un terminal ou après une mise à
  jour (Windows refuse d'ordinaire le premier plan à un programme qui ne l'a
  pas : `WindowFront.kt` se rattache un instant à la fenêtre active).
- **Tutoriels du PC** (visites guidées) : au premier lancement, celle du
  tableau de bord (avec la coque : saisie, recherche, mode discret, pilules des pages) ;
  à la première venue sur chaque autre page (et sur la vue d'un compte), la
  sienne. La page s'assombrit sauf l'élément présenté (découpe animée qui
  glisse d'un élément à l'autre, halo), une bulle l'explique en le suivant
  (Précédent, Suivant, Passer ; Échap passe, flèches pour changer
  d'étape) ; « Passer » ne vaut que pour la page, « Ne plus afficher les
  tutoriels » les coupe tous. Réglages › Tutoriels : « Revoir » la visite
  d'une page, ou « Réactiver tous les tutoriels ». Pages vues mémorisées
  sur le PC.
- **Pages du PC**, dans l'ordre des pilules : Tableau de bord, Objectifs,
  Recherche, Opérations (saisie rapide puis récurrences et mensualités),
  Budget, Projection, Bilan (onglets « Mois par mois » et « Bilan annuel »),
  Appareils, Réglages (avec la section Catégories).
- **Tableau de bord du PC** : panneaux de tailles différentes selon leur
  rôle. Rangée 1 : objectifs (ceux du mois s'ils sont fixés, sinon les
  objectifs globaux, en liste cochée avec la part réussie), patrimoine net
  posé à même le halo (variation du mois, brut et crédits), répartition en
  jauge d'arc (part du premier type au centre, légende aux étiquettes
  teintées). Rangée 2 : quatre indicateurs à mini-barres — patrimoine et
  taux d'épargne mois par mois, revenus et dépenses du mois jour par jour
  (`buildMonthDays`, même source que le tableau d'analyse ; jours à venir en
  gris), la barre en cours étiquetée de sa variation. Puis les dépenses par
  catégorie (barre segmentée à repères, liste des principales catégories,
  ligne d'alerte de la catégorie la plus en hausse), les dernières
  opérations et les comptes en tableaux légers (évolution, variation du
  mois, part, valeur ; « Réorganiser »). Chaque panneau a son menu « … ».
- **Répartitions en barre ou en cercle** (PC et téléphone ; le tableau de bord
  et l'accueil montrent une jauge, sans ce choix) : une icône sur
  chaque diagramme de répartition, sur la ligne du titre de sa tuile, bascule
  entre la barre et l'anneau, mêmes
  parts dans le même ordre et les mêmes teintes que la légende ; chaque
  diagramme garde sa forme, indépendamment des autres (tableau de bord,
  titres de chaque compte Bourse, accueil, onglet Comptes), mémorisée pour
  la prochaine visite. Sur le PC, la tuile garde sa
  taille quand on bascule.
- **Rapprochement avec le relevé de la banque** (vue d'un compte, tuile
  Relevés › « Rapprocher un relevé… ») : le fichier CSV exporté par le site de
  la banque est lu sans réglage (encodage, séparateur, lignes d'informations,
  colonnes Montant ou Débit/Crédit, dates et montants à la française) et
  comparé aux opérations du compte : même montant, dates à cinq jours au plus.
  Trois listes : lignes retrouvées ; lignes de la banque absentes de l'appli,
  avec libellé et catégorie proposés d'après les saisies passées, à cocher et
  corriger puis créer en une fois ; opérations de l'appli absentes du relevé.
  Rien n'est mémorisé (pas de pointage) ; le format exact de chaque banque reste
  à vérifier sur un vrai export.
- **Bilan › Mois par mois** (pilule) : dépenses et revenus des douze derniers mois,
  tous comptes : moyennes (dépenses, revenus, taux d'épargne), plus fortes
  hausses du dernier mois, barres mois par mois, tableau catégories × mois
  (moyenne des mois complets, écart du dernier mois). L'en-tête des mois du
  tableau reste en haut de la zone visible quand la page défile sous lui
  (jusqu'à la dernière ligne), et suit le défilement horizontal. Un clic sur
  une case ouvre ses opérations.
- **Recherche** (pilule, Ctrl+F) : recherche dans toutes les
  opérations (mots sans accents ni majuscules dans le libellé, les notes, la
  catégorie, les comptes ; montant exact ; filtres de compte, de catégorie, de
  période et de montant), total des résultats ; les 20 plus récentes
  d'abord, puis « Afficher 20 de plus » en bas de la liste (de nouveaux
  critères repartent à 20) ; sélection multiple (cases,
  Ctrl+clic, Maj+clic, tout sélectionner) pour **changer la catégorie** de
  plusieurs dépenses ou revenus d'un coup, ou les **supprimer** (confirmé ;
  refusé si une vente devenait impossible).
- **Opérations › Saisie rapide** (pilule ; la page continue avec les récurrences et les mensualités) : dépenses et revenus en série dans une
  grille au clavier (Entrée pour une nouvelle ligne, Ctrl+Entrée pour tout
  enregistrer) ; **Tab** passe d'une case à l'autre, compte et catégorie
  compris (`MenuCell` : soulignée quand elle a le focus, premières lettres
  tapées pour choisir, sans accents, majuscules ni espaces, « ali » →
  Alimentation ; Entrée, Espace ou ↓ ouvrent la liste, le focus revient
  sur la case après un choix), du montant à la date de la ligne suivante ;
  Tab après le montant de la dernière ligne crée une ligne vide, curseur
  sur sa date ; la croix de suppression est hors du parcours au clavier ;
  comptes et catégories dans l'ordre d'affichage ; catégorie proposée d'après le libellé ; montant sans signe =
  dépense, « + » = entrée ; tout est contrôlé puis enregistré en une fois.
- **Bilan › Bilan annuel** (pilule) : patrimoine au début et à la fin de
  l'année (avoirs et crédits restant dus), comptes, revenus et dépenses par
  catégorie, taux d'épargne, intérêts, dividendes, plus-values réalisées par
  titre ; **biens** achetés, ajoutés (déjà possédés) et vendus (plus-values) ;
  **crédits** (capital restant dû, capital remboursé, intérêts et assurance
  d'après le tableau d'amortissement) ; **export PDF** A4
  prêt à imprimer (générateur PDF minimal écrit pour l'appli, polices
  standard, sans bibliothèque).
- **Projection** (pilule) : patrimoine estimé à 5, 10, 20 ou 30 ans ;
  épargne mensuelle (par défaut la moyenne des douze derniers mois),
  rendements de l'épargne et de la bourse, part versée en bourse ; trois
  scénarios et courbe année par année. Comptes courants et biens (au prix
  d'achat) stables ; crédits remboursés selon leur tableau d'amortissement,
  le capital de chaque mensualité étant pris sur l'épargne mensuelle (crédits
  restant dus à l'horizon affichés). Une estimation, sans impôts ni
  inflation.
- **Budget** (pilule) : page de **planification** d'un mois type
  (le suivi se fait dans Objectifs) : entrées et investissements en lignes
  libres (nom et montant), **dépenses par catégorie** : une ligne par
  catégorie de dépense, son montant prévu chaque mois (le même nom que
  dans le suivi : budget et objectifs ne peuvent plus diverger). Les
  dépenses sont rangées dans **cinq groupes**, les mêmes partout (budget,
  objectifs du mois, cashflow, assistant ; `ExpenseTheme`) : **Charges
  fixes** (logement, assurances, abonnements, impôts, crédits, dont la
  ligne « Capital remboursé »), **Vie courante** (alimentation, transports,
  santé), **Plaisirs** (restaurants, sorties, loisirs, shopping), **Projets
  et occasions** (vacances, cadeaux), **Imprévus / Divers** (le reste, à
  garder petit) ; les **investissements** forment le sixième groupe (leur
  tuile, l'objectif « Investissements »). Le groupe d'une catégorie est tiré
  de son nom (mots-clés, `themeOfCategory` ; nom inconnu : Imprévus /
  Divers) ou choisi par le menu de sa ligne (« choisi », « D'après son
  nom » pour revenir ; `Budget.domains`). Les anciennes dépenses libres
  sont reprises : celles qui portent le nom d'une catégorie (singulier ou
  pluriel) deviennent son montant (`normalized`, ligne « cat:<catégorie> »),
  les autres restent « à rattacher » (menu « Rattacher », ou « × ») ; les
  anciens thèmes sont relus dans leur groupe (Vie quotidienne et Transports
  → Vie courante ; Logement, Abonnements et Crédit → Charges fixes).
  « Ajouter les catégories conseillées » crée celles qui manquent
  (Assurances, Restaurants, Vacances…), catalogue des nouveaux
  utilisateurs mis à jour.
  Tuile **« Comptes suivis »** : le réel du budget et des objectifs du mois
  vient de ces comptes, **comptés en entier quelle que soit la vue** ; par
  défaut les comptes courants joints (au moins deux propriétaires), sinon
  tous les comptes ; pastilles à cocher, « Par défaut » pour revenir
  (`Budget.accounts`, `budgetScope`). Groupes choisis et comptes suivis
  sont rangés dans le fichier d'échange (onglets « Groupes des
  catégories », ex-« Domaines du budget » du format 10, et « Comptes du
  budget ») ;
  **diagramme de cashflow (Sankey)** du budget sur
  quatre colonnes : entrées → budget → investissements (en haut) puis
  thèmes de dépenses (du plus fort au plus faible), puis reste →
  détail de chaque groupe ; rubans en courbes douces, teintes pastel par thème,
  étiquettes « Nom : montant » ; déficit visible. **Un seul budget pour toute
  la famille** (le même dans toutes les vues, comparé au réel de toute la
  famille), rangé dans le **fichier d'échange** (format 8, onglet Budget) ;
  dès deux profils, les **investissements sont rangés par membre** (membre
  choisi, sinon titulaire principal du compte suivi, sinon premier profil ;
  « + » par membre, menu « Changer de membre » sur chaque ligne ; colonne
  Membre du classeur) et le cashflow fait un thème par membre
  (« Investissements · Alex ») ; « Exporter » (tuile Cashflow) ouvre une
  **prévisualisation** : l'image exacte, et le choix de son apparence (clair
  ou sombre, palette de la brume ou thème enregistré, proposés d'après les
  réglages) ; « Exporter… »
  l'enregistre en PNG (tuile du schéma sur le fond de l'appli, 1 200 dp en
  double résolution, mode discret respecté ; `ui/components/SankeyExport.kt`
  et `SankeyExportDialog.kt`, rendu hors écran). Le schéma prend aussi les
  couleurs d'un thème enregistré (adoucies), dans l'appli comme à l'export ;
  le téléphone le garde sans l'afficher (base v8, table `plan`, texte
  `PlansDto`) et le rend tel quel au fichier.
- **Objectifs** (pilule, PC), en deux sections. **Objectifs
  globaux** : cibles suivies sur les données (patrimoine, compte, type de
  placement, épargne mensuelle, taux d'épargne), mises à jour à la main ou à
  cocher, avec rythme, date estimée et effort mensuel ; idées toutes prêtes
  (matelas de sécurité de trois mois de dépenses, remplir le PEA, apport pour
  un achat immobilier…). **Objectifs du mois** : **tirés tout seuls du
  budget**, un mois type global (plus rien à « fixer ») : une dépense
  maximale par groupe prévu et un objectif « Investissements » (au moins
  les investissements prévus) ; suivis sur les opérations des comptes suivis par
  le budget, comptés en entier (dépenses du groupe, mis de côté depuis les
  comptes courants suivis), états En cours, Tenu, Dépassé, Atteint, Manqué ;
  **détail par catégorie** à déplier sous chaque objectif de dépense, dépensé
  sur prévu (rouge au-delà ; capital remboursé et lignes à rattacher à
  part), un clic sur une
  catégorie ouvrant ses opérations du mois dans la Recherche ; navigation
  par mois et **historique** des mois écoulés (réussis sur fixés). Le mois en
  cours suit le budget : à chaque modification, à l'ouverture et au
  changement de jour, le PC garde ses objectifs avec ceux de la famille
  (`withCurrentMonthPlan`, date du premier du mois : deux PC écrivent la même
  chose) ; à la fin du mois ils restent figés. Les mois figés avec les
  anciens thèmes sont relus par groupe à l'affichage (`byGroup` : Logement
  et Crédit ne font plus qu'un objectif Charges fixes, cibles additionnées ;
  le fichier n'est pas modifié). Communs à toute la famille,
  rangés dans le fichier d'échange (format 8, onglets Objectifs et Objectifs
  du mois, colonne « ID vue » : « * » ; les objectifs globaux restent
  propres à chaque vue ; les anciens objectifs du mois fixés par profil sont
  gardés dans le fichier mais plus affichés).
- **Fusion élément par élément** (PC et téléphone, `core/data/sync/Merge.kt`,
  `SyncPlan.kt`) : chaque appareil garde la **dernière version commune**
  (PC : en mémoire ; téléphone : `sync-base.json.gz` dans son dossier privé).
  Quand les deux côtés ont changé, `planSync` fusionne par identifiant : un
  élément ajouté, modifié ou supprimé d'un seul côté prend ce changement ; un
  même élément changé différemment des deux côtés, ou supprimé d'un côté et
  modifié de l'autre, est présenté dans la fenêtre de choix par élément
  (`MergeConflictsDialog`, partagée) ; un élément supprimé mais encore
  utilisé (compte d'une opération ajoutée ailleurs) est rétabli. Les éléments
  sont comparés dans leur forme canonique (`canonicalBackup`) mais gardés
  d'origine (l'ordre des lignes compte pour les mensualités). Le résultat
  est vérifié (`validateBackup`) ; s'il est incohérent (deux cours du même
  actif le même jour…), ou sans version commune connue, la fenêtre « Quelle
  version garder ? » reste le dernier recours.
- **Historique des modifications** (format 9, onglet Historique) : chaque
  envoi de changements par un appareil y laisse une ligne (appareil, instant,
  « 3 ajouts, 1 modification »), comptée depuis la dernière version commune
  (`core/data/sync/History.kt`) ; les 20 plus récentes sont gardées, les
  historiques des deux côtés réunis à la fusion. L'historique est hors de
  l'empreinte : il ne déclenche jamais de synchronisation ni de conflit. PC :
  page Appareils ; téléphone : gardé avec le budget (table `plan`).
- **Synchronisation Wi-Fi** (`core/data/link`, page Appareils du PC, Réglages ›
  Synchronisation Wi-Fi du téléphone) : **désactivée par défaut** des deux
  côtés (interrupteur page Appareils ou Réglages sur le PC, réglages du
  téléphone) ; désactivée, rien n'écoute ni n'est tenté. Voir
  `doc/PLAN_SYNCHRO.md`.
- **Couples d'appareils** (format 9, onglet Appareils) : chaque PC inscrit ses
  couples avec les téléphones (appairage, dernière synchronisation, retrait),
  le téléphone les siens avec les PC ; les listes sont réunies à chaque
  échange (la ligne la plus récente l'emporte), hors de l'empreinte. La page
  Appareils du PC en tire le schéma de l'écosystème : téléphone au centre, PC
  en cercle autour (ellipse à la largeur de la carte ; nombre pair : en
  diagonale), liens en courbes douces avec la date de dernière
  synchronisation dans une pastille, pointillés après une semaine sans
  synchronisation ; chaque appareil flotte doucement à son rythme (cycle de
  8 s, animation lue au dessin seulement, sans recomposition).
- **Appareils à des versions différentes** : un fichier d'échange écrit par
  une version plus récente (format plus grand que `kBackupVersion`, lu dans
  l'onglet Fichier avant tout le reste, ou dans le champ `version` d'un export
  JSON) est refusé avec son format (`BackupRead.Invalid.newerFormat`) : le PC
  et le téléphone affichent « Mise à jour nécessaire » (`newerFormatText` :
  différence de version entre les appareils, mettre à jour cette appli,
  données intactes en attendant) avec « Rechercher la mise à jour ». Le
  fichier n'est jamais réécrit tant qu'il est refusé. Fermée, la fenêtre
  revient au lancement suivant tant que le problème demeure. Seules les
  versions qui contiennent cette fenêtre la montrent : une appli plus
  ancienne garde son simple message d'échec.
- **Reprise des fichiers d'avant le format 8** : au lancement et à
  l'ouverture d'une source, si le fichier d'échange n'a ni budget ni
  objectifs, le PC reprend `budget-famille.json` (sinon le budget du premier
  profil qui en a un) et les `goals*.json` de chaque vue, rangés à côté des
  réglages ; une fois le fichier relu et complété, ces fichiers sont renommés
  `*.avant-format-8` (gardés, plus jamais repris). La démonstration les relit
  à chaque ouverture (elle n'est jamais enregistrée).
- **Dossier des données du PC** : le fichier d'échange est lu, puis surveillé
  (2 s) ; une modification du PC est écrite 1,5 s plus tard (fichier
  temporaire, puis remplacement atomique), une modification faite en dehors
  de l'appli est relue et fusionnée par empreintes (le fichier est relu avant
  d'écraser). Le téléphone, lui, passe par la synchronisation Wi-Fi.
  Un fichier illisible n'est jamais écrasé. Si des modifications ne peuvent
  pas être écrites (conflit, fichier refusé), la fermeture et le changement de
  source proposent d'en **enregistrer une copie**. Les **cours automatiques**
  sont aussi récupérés par le PC (voir « Cours automatiques »).
- **Vérification sans fenêtre** : `PatrimoinePlus.exe --verifier <fichier>`
  lit et vérifie un fichier d'échange (code de sortie 0 s'il est valide) et
  montre une date en français (contrôle de la JVM embarquée).
- **Sauvegardes automatiques du PC** : une par jour (au lancement, à
  l'ouverture d'un dossier et au changement de jour), dans le sous-dossier
  `Sauvegardes PC` du dossier des données : `patrimoineplus-pc-AAAA-MM-JJ.xlsx`, même
  classeur que le fichier d'échange, écrit dans un fichier temporaire puis
  renommé ; les **7 plus récentes** gardées, les autres fichiers jamais
  touchés (noms distincts de ceux du téléphone : aucun conflit). Rien en
  démonstration ni sans compte. Réglages › Données : date de la dernière
  et « Sauvegarder maintenant » (`desktop/.../data/PcBackup.kt`).
- Réglages de l'appli PC : `%APPDATA%\PatrimoinePlus\desktop.properties`.
- **Enregistrer sous** (export du cashflow, bilan annuel en PDF, copie des
  données ; `desktop/.../SaveChooser.kt`) : l'extension est ajoutée si elle
  manque ; un fichier qui existe déjà n'est remplacé qu'après confirmation
  (« Remplacer » ou « Annuler », qui laisse choisir un autre nom).
- Un installateur `.msi` est possible gratuitement (le plugin Compose
  télécharge WiX lui-même).

## Synchronisation avec le PC

Le téléphone et les PC se synchronisent **directement par le Wi-Fi de la
maison**, sans appli tierce ni serveur sur internet (`core/data/link`,
conception détaillée dans `doc/PLAN_SYNCHRO.md`). **Désactivée par défaut**
des deux côtés.

- **Rôles** : chaque PC est un petit serveur (port TCP 47801, découverte
  UDP 47800) qui écoute seulement quand la synchronisation est activée, sur
  un réseau familial, avec un téléphone appairé (ou pendant un appairage).
  Le téléphone est le **relais** : il passe d'un PC à l'autre et porte les
  modifications. Le PC décide (`PeerSyncServer`) ; le téléphone applique.
- **PC par PC** (téléphone, Réglages › Synchronisation Wi-Fi) : chaque PC
  appairé a un interrupteur « automatique » (`PairedPc.auto`, vrai par
  défaut, gardé dans `appareils.json` du téléphone, jamais dans le fichier
  d'échange, conservé si le PC est appairé de nouveau) et un bouton
  « Synchroniser ». La synchronisation automatique (`WifiSyncer.sync` :
  retour au premier plan, 4 s après une modification, tâche de fond) ne
  joint que les PC en automatique ; « Synchroniser » (`syncNow(id)`) ne
  joint que ce PC, même hors automatique ; « Tout synchroniser »
  (`syncNow()`, à partir de deux PC) les joint tous. Sans PC en
  automatique, rien n'est tenté automatiquement. Un PC seul injoignable est
  nommé dans l'état. Après un appairage, seul le nouveau PC est joint.
- **Appairage** : PC › page Appareils › « Appairer le téléphone » affiche un
  QR code (adresse, port, clé de la paire, valable 5 min) ; le téléphone le
  scanne (Réglages › Synchronisation Wi-Fi). La clé est gardée en clair dans
  les réglages de chaque appareil (usage familial). Un PC de plus = un
  appairage de plus avec le même téléphone.
- **Réseau familial** : le Wi-Fi de l'appairage (nom du réseau et box) est
  retenu ; ailleurs, ou sur un Wi-Fi facturé, rien n'est tenté. Le téléphone
  demande la localisation à l'appairage (Android l'exige pour lire le nom du
  Wi-Fi).
- **Échanges** : messages chiffrés (AES-GCM, clé de la paire), protégés du
  rejeu (±5 min). Le téléphone se synchronise au premier plan, quelques
  secondes après chaque saisie, et en tâche de fond (WorkManager, toutes les
  15 min, Wi-Fi non facturé).
- **Décision** (`core/data/sync`) : par **empreintes de contenu** (SHA-256 de
  la forme canonique), jamais par les dates. Version commune connue : seul un
  côté a changé → il est adopté ; les deux → **fusion élément par élément** ;
  un même élément modifié des deux côtés, ou supprimé d'un côté et modifié de
  l'autre → le **PC demande** lequel garder (le téléphone attend). La
  version commune n'est retenue qu'après l'accusé de réception du téléphone.
- **Priorités** (`planSync`) : un appareil **sans aucun compte n'écrase
  jamais l'autre** — celui qui a des données les transmet, deux appareils
  vides ne font rien. Au **premier échange** d'un couple (sans version
  commune), les données **modifiées le plus récemment** (`lastModified` : la
  plus récente mise à jour des comptes, catégories, actifs, opérations et
  envois de l'historique ; une suppression seule n'a pas de date) écrasent
  les autres ; à égalité, le PC demande. Le PC écrasé en garde d'abord une
  copie `Sauvegardes PC/patrimoineplus-pc-avant-synchro-<instant>.xlsx`
  (jamais supprimée par la rotation). Changer de dossier des données oublie
  les versions communes avec les téléphones. Par sécurité, le téléphone
  refuse aussi des données sans compte s'il en a.
- **Avant tout remplacement** des données du téléphone, une sauvegarde de
  sécurité est faite dans `Documents/PatrimoinePlus`.
- **Fermeture du PC** : si le téléphone n'a pas encore reçu les dernières
  modifications, la fermeture attend son passage (« Transmis ✓ »), ou
  « Fermer quand même ». En option : rester dans la zone de notification à la
  fermeture, démarrer avec Windows (clé `Run` de l'utilisateur, argument
  `--demarrage`).
- **Une seule appli PC à la fois** (`SingleInstance`) : la première tient
  un verrou sur la boucle locale (port 47799, pas de fenêtre du pare-feu) ;
  un second lancement la remet au premier plan (restaurée si réduite) puis
  se ferme ; au démarrage avec Windows, il se ferme sans rien afficher.
- **Diagnostic** : lancer un appairage (ou l'écoute de la synchronisation)
  arrête le diagnostic qui tournait avec son propre serveur ; page
  Appareils du PC et Réglages du téléphone ; le
  diagnostic se sert du serveur de la synchronisation s'il écoute déjà.

### Mise en place de la synchronisation Wi-Fi

1. **PC** : ouvrir le dossier des données (par exemple
   `Documents\PatrimoinePlus`), puis page **Appareils** › « Activer ». Si
   Windows demande d'autoriser PatrimoinePlus, cocher **Réseaux privés**.
2. « **Appairer le téléphone** » : un QR code s'affiche.
3. **Téléphone**, sur le Wi-Fi de la maison : Réglages › Synchronisation
   Wi-Fi › « Scanner le QR code » ; autoriser l'appareil photo et la
   localisation.
4. **Vérifier** : la page Appareils du PC montre le téléphone et l'heure de
   la dernière synchronisation ; une dépense saisie sur le téléphone apparaît
   sur le PC quelques secondes plus tard.
5. **Autres PC** : recommencer les étapes 1 à 3 sur chacun ; le schéma de
   l'écosystème les montre tous autour du téléphone.

En cas d'échec, lancer le **diagnostic** des deux côtés (page Appareils du
PC, Réglages du téléphone) : il montre si le téléphone voit le PC sur le
réseau. Dans un tableur, ne jamais modifier les colonnes repliées
(identifiants) du fichier d'échange.

## Cours automatiques

Les comptes Bourse se valorisent seuls : il suffit de saisir les ordres.

- **Source** : Yahoo Finance (API publique non officielle, sans clé,
  `data/market/YahooQuoteSource.kt`). Seuls des ISIN et des symboles sont
  envoyés, jamais de quantité ni de montant ; le fournisseur voit toutefois
  quels titres sont suivis et l'adresse IP. Permission `INTERNET`.
- **Identifiant** : l'ISIN de chaque actif (saisi à la création d'un actif
  dans un ordre, ou dans la fiche de l'actif en touchant sa position).
  L'appli cherche la cotation **en euros** : correspondance directe adoptée
  automatiquement (LU1681043599 → CW8.PA) ; sinon, dans la fiche, « Chercher
  la cotation » essaie le même symbole sur les places de la zone euro
  (IE00B4L5Y983 → IWDA.AS) et montre le titre trouvé pour confirmation. Le
  symbole peut aussi être saisi à la main (colonne `ticker`, schéma v2).
- **Quand** : à l'ouverture d'un compte Bourse et par une tâche de fond
  quotidienne (avec réseau), au plus toutes les 4 heures ; « Actualiser » ou
  tirer la vue vers le bas pour forcer.
- **Historique** : à la première mise à jour, les clôtures de fin de mois
  depuis le premier ordre sont enregistrées (courbe de la valeur et
  patrimoine justes sur tout l'historique) ; ensuite, seuls les mois manquants
  et le dernier cours.
- **Sans réseau ou titre introuvable** : le dernier cours connu reste utilisé ;
  « Saisir des cours » permet toujours la saisie manuelle.
- **Sur le PC** (dossier des données seulement, jamais en démonstration) :
  mêmes règles, partagées dans `core` (`data/market/QuoteFetch.kt` :
  `fetchQuotes`, `withQuotes`, `startDate`) ; au lancement, à l'ouverture
  d'un dossier puis à chaque contrôle du jour (chaque minute), au plus
  toutes les 4 heures (instant de la dernière réussite dans les réglages,
  `quotes_at`) ; « Actualiser les cours » dans la tuile Positions d'un compte
  Bourse. Récupérés en arrière-plan, puis rangés dans le fichier d'échange
  comme une saisie (cours du même jour remplacé, symbole noté sur l'actif) :
  le téléphone les reçoit à la synchronisation suivante.

## Lancement et verrou

- **Lancement** : l'écran de démarrage système montre la tuile violette et
  la carte, sans ombre (`res/drawable/splash_logo.xml`, bibliothèque
  `core-splashscreen`) ;
  l'animation Compose prend le relais au même endroit et à la même taille
  (l'écran système reste affiché jusqu'à ce que le logo soit mesuré, 1,5 s au
  plus) : l'ombre longue s'allonge à 45° jusqu'au bord de la tuile ; puis
  le logo remonte et le nom et le bouton apparaissent
  (≈ 1,9 s, `ui/lock/LockScreen.kt`, étapes dans `ui/components/Logo.kt`). Animation sautée si les animations du téléphone
  sont désactivées.
- **Écran de connexion** : toujours franchi au lancement. Avec le verrou, le
  bouton « Déverrouiller » demande l'empreinte ou le code du téléphone
  (`BIOMETRIC_STRONG` ou `DEVICE_CREDENTIAL`) — plus de demande automatique ;
  sans verrou, « Entrer » ouvre l'appli. Il s'efface en fondu.
- **Verrou** : désactivé par défaut ; interrupteur dans Réglages › Sécurité,
  qui demande une première authentification pour s'activer. Une fois activé,
  l'écran de connexion revient (sans animation) après une minute ou plus en
  arrière-plan (`domain/rules/Safety.kt` : `shouldLock`, `gateShown`).
- L'écran se pose par-dessus l'appli, qui garde son état ; le contenu dessous
  est retiré de l'accessibilité. Choix assumé : l'aperçu des applis récentes et
  les captures d'écran restent permis (pas de `FLAG_SECURE`).

## Reste à faire

- Archivage d'un actif (la fiche permet le renommage, l'ISIN et le symbole).
- ISIN des positions initiales : à compléter dans la fiche de l'actif.
- Cours d'un titre coté seulement hors zone euro : pas de conversion de devise
  (saisie manuelle des cours).
- Légende de la répartition coupée avec une police système à 130 %.
- Fond qui peut clignoter au démarrage en mode clair forcé quand le téléphone
  est en sombre.
- PC : barre de titre Windows claire même en mode sombre ; sélecteur de
  dossier de Java (pas celui de l'Explorateur).
- Téléphone : quand la liste des opérations tient sur l'écran, le bouton « + »
  peut recouvrir le montant de la dernière ligne.

## Conventions de code

- Indentation par tabulations (largeur 4).
- Constantes préfixées `k`, variables locales `v`, paramètres `in`.
- Un commentaire par classe et par fonction ; commentaires et textes en français.
- Alignement des `=` et des commentaires de fin de ligne sur les déclarations
  consécutives.
- Commits en français, style Conventional Commits.

Conséquence connue : un paramètre de méthode redéfinie (par exemple
`onCreate(inSavedInstanceState)`) porte un autre nom que dans la classe
parente, ce qui produit une alerte du compilateur Kotlin sans effet.
