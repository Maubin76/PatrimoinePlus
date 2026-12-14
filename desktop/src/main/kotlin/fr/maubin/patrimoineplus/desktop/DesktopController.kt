package fr.maubin.patrimoineplus.desktop

import fr.maubin.patrimoineplus.data.backup.BackupFile
import fr.maubin.patrimoineplus.data.edit.DataEditor
import fr.maubin.patrimoineplus.data.edit.EditResult
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.DesktopSettings
import fr.maubin.patrimoineplus.desktop.data.Source
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.desktop.data.WorkspaceState
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.entry.EntryData
import fr.maubin.patrimoineplus.ui.entry.EntryForm
import fr.maubin.patrimoineplus.ui.entry.newEntryForm
import fr.maubin.patrimoineplus.ui.search.SearchQuery
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.goals.Goals
import fr.maubin.patrimoineplus.ui.entry.BatchRow
import fr.maubin.patrimoineplus.ui.entry.checkBatchRow
import fr.maubin.patrimoineplus.ui.projection.ProjectionInput
import fr.maubin.patrimoineplus.ui.report.annualReportPdf
import fr.maubin.patrimoineplus.ui.report.buildAnnualReport
import fr.maubin.patrimoineplus.ui.entry.buildEntry
import fr.maubin.patrimoineplus.ui.entry.checkEntry
import fr.maubin.patrimoineplus.ui.entry.withReferences
import fr.maubin.patrimoineplus.data.bank.BankLine
import fr.maubin.patrimoineplus.data.bank.BankRead
import fr.maubin.patrimoineplus.data.bank.readBankCsv
import java.nio.file.Files
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.file.Path
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import fr.maubin.patrimoineplus.domain.calc.propertyItems
import fr.maubin.patrimoineplus.domain.model.Transaction
import fr.maubin.patrimoineplus.domain.model.TransactionKind
import fr.maubin.patrimoineplus.ui.entry.editEntryForm
import fr.maubin.patrimoineplus.ui.property.PurchaseForm
import fr.maubin.patrimoineplus.ui.property.SaleForm
import fr.maubin.patrimoineplus.ui.property.editPurchaseForm
import fr.maubin.patrimoineplus.ui.property.editSaleForm
import fr.maubin.patrimoineplus.ui.planning.RecurrenceForm
import fr.maubin.patrimoineplus.ui.theme.ColorTheme

import fr.maubin.patrimoineplus.domain.calc.scoped
import fr.maubin.patrimoineplus.domain.calc.kDefaultProfileId

import fr.maubin.patrimoineplus.domain.calc.scopeOf
import fr.maubin.patrimoineplus.domain.calc.kFamilyView

import fr.maubin.patrimoineplus.domain.calc.ProfileRemoval
import fr.maubin.patrimoineplus.domain.calc.profileRemoval
import fr.maubin.patrimoineplus.desktop.ui.tour.Tours
import fr.maubin.patrimoineplus.desktop.ui.tour.kTourAccount
import fr.maubin.patrimoineplus.desktop.update.DesktopUpdater
import fr.maubin.patrimoineplus.ui.components.UpdateUiState
import fr.maubin.patrimoineplus.data.update.UpdateOffer
import fr.maubin.patrimoineplus.data.update.UpdateCheck
import fr.maubin.patrimoineplus.data.update.UpdatePlatform
import fr.maubin.patrimoineplus.data.update.checkUpdate
import fr.maubin.patrimoineplus.data.update.findUpdate
import fr.maubin.patrimoineplus.data.update.downloadAsset
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import fr.maubin.patrimoineplus.desktop.data.PcBackup
import fr.maubin.patrimoineplus.desktop.data.PcBackupResult
import fr.maubin.patrimoineplus.desktop.data.kPcBackupFolder
import fr.maubin.patrimoineplus.desktop.data.kPcBackupKept
import fr.maubin.patrimoineplus.desktop.data.LoadStatus
import fr.maubin.patrimoineplus.data.withBudget
import fr.maubin.patrimoineplus.data.withGoals
import fr.maubin.patrimoineplus.data.market.QuoteSource
import fr.maubin.patrimoineplus.data.market.QuoteOutcome
import fr.maubin.patrimoineplus.data.market.fetchQuotes
import fr.maubin.patrimoineplus.data.market.withQuotes
import fr.maubin.patrimoineplus.data.market.kQuotesStaleMillis
import fr.maubin.patrimoineplus.desktop.data.NetworkDiagnostic
import fr.maubin.patrimoineplus.desktop.data.pcInfo
import fr.maubin.patrimoineplus.desktop.update.appVersion
import java.util.UUID
import fr.maubin.patrimoineplus.desktop.data.PeerService
import fr.maubin.patrimoineplus.desktop.data.PeerStore
import fr.maubin.patrimoineplus.desktop.data.PeerData
import fr.maubin.patrimoineplus.ui.components.Backdrop
import fr.maubin.patrimoineplus.ui.components.parseBackdropColor
import fr.maubin.patrimoineplus.ui.components.backdropCode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.nio.file.StandardCopyOption
import fr.maubin.patrimoineplus.desktop.data.NavPosition
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import fr.maubin.patrimoineplus.ui.budget.normalized
import fr.maubin.patrimoineplus.ui.budget.missingSuggestions

private const val kDayCheckMillis = 60_000L										// contrôle du changement de jour

/*
	Fermeture retenue le temps que le téléphone reçoive les dernières
	modifications du PC.
	phones : téléphones qui ne les ont pas encore
	done   : vrai une fois tout transmis (fermeture imminente)
*/
data class ExitWait(
	val phones : List<String>,
	val done   : Boolean
)

/*
	Écran principal de l'appli PC.
	label : libellé de la barre latérale
*/
enum class Screen(val label: String)
{
	DASHBOARD("Tableau de bord"),												// patrimoine, comptes, opérations récentes
	GOALS("Objectifs"),															// objectifs chiffrés ou à cocher
	SEARCH("Recherche"),														// recherche et modification groupée des opérations
	OPERATIONS("Opérations"),													// saisie rapide en grille, puis récurrences et mensualités
	BUDGET("Budget"),															// budget prévisionnel et cashflow
	PROJECTION("Projection"),													// patrimoine à quelques années
	REPORT("Bilan"),															// mois par mois (analyse) et bilan annuel, PDF
	DEVICES("Appareils"),														// synchronisation avec le téléphone : appairage, état, diagnostic
	SETTINGS("Réglages")														// source, apparence, catégories
}

/*
	Onglet de l'écran Bilan.
	label : libellé de l'onglet
*/
enum class ReportTab(val label: String)
{
	MONTHLY("Mois par mois"),													// dépenses et revenus des douze derniers mois
	ANNUAL("Bilan annuel")														// bilan d'une année, PDF
}

/*
	Rubrique des réglages, ouverte depuis sa tuile.
	label : titre de la tuile et de la rubrique
	hint  : ligne sous le titre de la rubrique ouverte
*/
enum class SettingsSection(
	val label : String,
	val hint  : String
)
{
	DATA("Données", "Dossier des données, sauvegardes et démonstration"),
	APPEARANCE("Apparence", "Clair ou sombre, barre de navigation, couleurs des données et fond"),
	SYNC("Synchronisation", "Wi-Fi de la maison et fonctionnement en arrière-plan"),
	PRIVACY("Confidentialité", "Montants masqués sur tous les écrans"),
	PROFILES("Profils", "Les membres de la famille et leurs comptes"),
	TOURS("Tutoriels", "Visites guidées de chaque page"),
	ASSISTANT("Assistant", "Le compagnon qui résume le mois"),
	UPDATES("Mises à jour", "Version installée et nouvelles versions"),
	CATEGORIES("Catégories", "Catégories de dépense et de revenu, rangées dans les groupes du budget")
}

/*
	Position dans l'appli.
	screen    : écran principal
	accountId : compte ouvert depuis le tableau de bord ; null sinon
	month     : mois affiché dans la vue d'un compte Courant ; null : mois courant
	section   : rubrique des réglages ouverte ; null : grille des tuiles
*/
data class Navigation(
	val screen    : Screen           = Screen.DASHBOARD,
	val accountId : String?          = null,
	val month     : YearMonth?       = null,
	val section   : SettingsSection? = null
)

/*
	Panneau latéral de saisie ouvert. Chaque ouverture porte un numéro : un
	nouveau panneau repart toujours d'une saisie neuve, même identique.
*/
sealed interface Panel
{
	// Numéro d'ouverture (remet la saisie à zéro).
	val token: Long

	/*
		Saisie ou modification d'une opération.
		form  : formulaire de départ
		token : numéro d'ouverture
	*/
	data class Operation(val form: EntryForm, override val token: Long = 0) : Panel

	/*
		Création (accountId null) ou modification d'un compte.
		accountId : compte modifié ; null pour en créer un
		token     : numéro d'ouverture
	*/
	data class AccountSheet(val accountId: String?, override val token: Long = 0) : Panel

	/*
		Création (categoryId null) ou modification d'une catégorie.
		categoryId : catégorie modifiée ; null pour en créer une
		kind       : nature d'une nouvelle catégorie
		token      : numéro d'ouverture
	*/
	data class CategorySheet(
		val categoryId     : String?,
		val kind           : CategoryKind = CategoryKind.EXPENSE,
		override val token : Long         = 0
	) : Panel

	/*
		Nouveau relevé de la banque.
		accountId : compte
		token     : numéro d'ouverture
	*/
	data class Statement(val accountId: String, override val token: Long = 0) : Panel

	/*
		Saisie manuelle des cours des positions d'un compte Bourse.
		accountId : compte Bourse
		token     : numéro d'ouverture
	*/
	data class Prices(val accountId: String, override val token: Long = 0) : Panel

	/*
		Nouvelle position initiale d'un compte Bourse.
		accountId : compte Bourse
		token     : numéro d'ouverture
	*/
	data class OpeningPosition(val accountId: String, override val token: Long = 0) : Panel

	/*
		Fiche d'un actif (nom, ISIN, symbole).
		assetId : actif
		token   : numéro d'ouverture
	*/
	data class AssetSheet(val assetId: String, override val token: Long = 0) : Panel

	/*
		Achat d'un bien (compte Immobilier ou Collection), nouveau ou modifié.
		form  : saisie de départ
		token : numéro d'ouverture
	*/
	data class Purchase(val form: PurchaseForm, override val token: Long = 0) : Panel

	/*
		Vente d'un bien, nouvelle ou modifiée.
		form  : saisie de départ
		token : numéro d'ouverture
	*/
	data class Sale(val form: SaleForm, override val token: Long = 0) : Panel

	/*
		Opération récurrente, nouvelle ou modifiée.
		form  : saisie de départ
		token : numéro d'ouverture
	*/
	data class Recurring(val form: RecurrenceForm, override val token: Long = 0) : Panel

	/*
		Thème de couleurs personnalisé, nouveau ou modifié.
		themeId : thème modifié ; null pour en créer un
		token   : numéro d'ouverture
	*/
	data class ThemeSheet(val themeId: String?, override val token: Long = 0) : Panel
}

/*
	Action retenue parce que des modifications n'ont pas pu être écrites dans
	le fichier d'échange (fermeture, changement de source) : l'utilisateur
	choisit d'enregistrer une copie, de continuer quand même ou d'annuler.
	label  : action retenue, en clair (« Fermer l'appli »…)
	reason : état de la synchronisation, en clair
	run    : action à exécuter si l'utilisateur continue
*/
data class PendingAction(
	val label  : String,
	val reason : String,
	val run    : () -> Unit
)

/*
	Relevé de la banque ouvert pour le rapprocher d'un compte.
	accountId : compte rapproché
	fileName  : nom du fichier lu
	lines     : lignes du relevé
	skipped   : lignes illisibles ignorées
*/
data class BankSession(
	val accountId : String,
	val fileName  : String,
	val lines     : List<BankLine>,
	val skipped   : Int
)

private val kLocalNetwork = fr.maubin.patrimoineplus.data.link.NetworkId(fr.maubin.patrimoineplus.data.link.NetworkId.kKindWifi, "Réseau de test")	// réseau simulé de l'écoute locale (tests)

/*
	Contrôleur de l'appli PC : source des données (dossier des données ou
	démonstration), réglages mémorisés (apparence, mode discret, couleurs),
	navigation et panneau de saisie. Sans interface : testable seul.
	inConfig    : fichier des réglages
	inWorkspace : espace de travail (données)
	inScope     : portée de la surveillance du fichier d'échange ; null pour ne pas surveiller
	inClock     : horloge (horodatages des modifications, date du jour)
	inUpdater   : mises à jour (GitHub, dossier de l'appli) ; null : pas de vérification
	inQuotes    : source des cours automatiques ; null : pas de cours automatiques
	inLocalOnly : écoute Wi-Fi sur la boucle locale et un port libre seulement, sur un réseau simulé (tests : rien sur le réseau, pas de fenêtre du pare-feu, même résultat sur toute machine)
	inStartup   : inscrit ou retire le démarrage avec Windows ; rend la raison d'un échec, null si c'est fait
*/
class DesktopController(
	private val inConfig    : DesktopConfig,
	private val inWorkspace : Workspace,
	private val inScope     : CoroutineScope?,
	private val inClock     : Clock = Clock.systemDefaultZone(),
	private val inUpdater   : DesktopUpdater? = null,
	private val inQuotes    : QuoteSource?    = null,
	private val inLocalOnly : Boolean         = false,
	private val inStartup   : (Boolean) -> String? = WindowsStartup::set
)
{
	private val fSettings   = MutableStateFlow(inConfig.load())					// réglages
	private val fNavigation = MutableStateFlow(Navigation())					// position
	private val fPanel      = MutableStateFlow<Panel?>(null)					// panneau ouvert
	private val fPending    = MutableStateFlow<PendingAction?>(null)			// action retenue (modifications non écrites)
	private val fNotice     = MutableStateFlow<String?>(null)					// message ponctuel du bandeau
	private val fBank       = MutableStateFlow<BankSession?>(null)				// relevé en cours de rapprochement
	private val fQuery      = MutableStateFlow(SearchQuery())					// critères de la recherche
	private val fFocus      = MutableStateFlow(0)								// demandes de focus du champ de recherche (Ctrl+F)
	private val fBatch      = MutableStateFlow<List<BatchRow>>(emptyList())	// lignes de la saisie en grille
	private val fReportTab  = MutableStateFlow(ReportTab.ANNUAL)				// onglet affiché du bilan
	private val fProjection = MutableStateFlow<ProjectionInput?>(null)			// hypothèses de la projection ; null : par défaut
	private val fUpdate     = MutableStateFlow<UpdateUiState?>(null)			// fenêtre de mise à jour ; null sans
	private val fExit       = MutableStateFlow(false)							// fermeture demandée (remplacement par la nouvelle version)
	private var fDownload   : Job? = null										// téléchargement en cours
	private val fBackup     = PcBackup(inClock)									// sauvegardes quotidiennes du PC
	private val fBackupInfo = MutableStateFlow<String?>(null)					// état des sauvegardes (réglages) ; null sans dossier
	private var fRowKeys    = 0L												// identifiants des lignes de la grille
	private var fTokens     = 0L												// numéros d'ouverture des panneaux
	private val fQuoting    = MutableStateFlow(false)							// cours en cours de récupération
	private val fExitWait   = MutableStateFlow<ExitWait?>(null)				// fermeture en attente du téléphone ; null sans
	private var fExitAction : (() -> Unit)? = null								// fermeture retenue
	private val fPeers      = PeerService(
		inInfo     = { pcInfo(fSettings.value, inUpdater?.version ?: appVersion()) },
		inStore    = PeerStore(inConfig.folder),
		inData     = object : PeerData
		{
			override fun read(): BackupFile = onUi { inWorkspace.file }
			override fun adopt(inFile: BackupFile, inNote: String?)
			{
				onUi { inWorkspace.edit { EditResult.Done(inFile) }; inNote?.let { fNotice.value = it } }
			}
			override fun safetyCopy() { onUi { copyBeforeReplace() } }
			override fun notice(inText: String) { onUi { fNotice.value = inText } }
		},
		inAuthor   = { inWorkspace.author },
		inClock    = inClock,
		inPort     = if (inLocalOnly) 0 else fr.maubin.patrimoineplus.data.link.kLinkPort,
		inBeacon   = if (inLocalOnly) 0 else fr.maubin.patrimoineplus.data.link.kDiscoveryPort,
		inBind     = if (inLocalOnly) java.net.InetAddress.getLoopbackAddress() else null,
		inNetworks = if (inLocalOnly) { { listOf(kLocalNetwork) } } else { { fr.maubin.patrimoineplus.desktop.data.currentNetworks() } }
	)																			// synchronisation Wi-Fi avec le téléphone
	private val fDiagnostic = NetworkDiagnostic(
		inInfo     = { pcInfo(fSettings.value, inUpdater?.version ?: appVersion()) },
		inClock    = inClock,
		inNetworks = if (inLocalOnly) { { listOf(kLocalNetwork) } } else { { fr.maubin.patrimoineplus.desktop.data.currentNetworks() } },
		inPort     = if (inLocalOnly) 0 else fr.maubin.patrimoineplus.data.link.kLinkPort,
		inBeacon   = if (inLocalOnly) 0 else fr.maubin.patrimoineplus.data.link.kDiscoveryPort,
		inBind     = if (inLocalOnly) java.net.InetAddress.getLoopbackAddress() else null,
		inShared   = { fPeers.port.takeIf { it > 0 } }
	).also { inDiag ->
		fPeers.onHello      = inDiag::noteVisit
		fPeers.beforeListen = { if (inDiag.state.value.running && !inDiag.state.value.shared) inDiag.stop() }	// le diagnostic rend les ports à la synchronisation (appairage)
		fPeers.afterStop    = { if (inDiag.state.value.shared) inDiag.stop() }		// plus de serveur partagé
	}																			// diagnostic réseau (se sert du serveur de la synchronisation s'il écoute)
	private val fDirty      = MutableStateFlow(false)							// saisie du panneau ouvert modifiée et pas enregistrée
	private val fDiscard    = MutableStateFlow<(() -> Unit)?>(null)			// action qui perdrait la saisie, en attente de confirmation

	// Moteur de modification des données.
	val editor = DataEditor(inClock)

	// Panneau de saisie ouvert ; null sans panneau.
	val panel: StateFlow<Panel?> = fPanel

	// Synchronisation Wi-Fi avec le téléphone.
	val peers: PeerService get() = fPeers

	// Diagnostic réseau (essai de la synchronisation).
	val diagnostic: NetworkDiagnostic get() = fDiagnostic

	// Fermeture en attente du téléphone ; null sans.
	val exitWait: StateFlow<ExitWait?> = fExitWait

	// Vrai pendant la récupération des cours.
	val quoting: StateFlow<Boolean> = fQuoting

	// Vrai si les cours automatiques sont possibles (dossier des données, source de cours).
	val canQuote: Boolean get() = inQuotes != null && inScope != null && workspace.value.source is Source.Folder

	// Action qui ferait perdre la saisie en cours, en attente de confirmation ; null sinon.
	val discard: StateFlow<(() -> Unit)?> = fDiscard

	// Réglages courants.
	val settings: StateFlow<DesktopSettings> = fSettings

	// Position courante.
	val navigation: StateFlow<Navigation> = fNavigation

	// Données et état de la lecture.
	val workspace: StateFlow<WorkspaceState> = inWorkspace.state

	// Action retenue faute d'avoir pu écrire les modifications ; null sinon.
	val pending: StateFlow<PendingAction?> = fPending

	// Message ponctuel à montrer dans le bandeau ; null sans message.
	val notice: StateFlow<String?> = fNotice

	// Critères de la recherche dans les opérations.
	val query: StateFlow<SearchQuery> = fQuery

	// Compteur des demandes de focus du champ de recherche (Ctrl+F).
	val searchFocus: StateFlow<Int> = fFocus

	// Lignes de la saisie en grille (gardées en changeant d'écran).
	val batch: StateFlow<List<BatchRow>> = fBatch

	// Onglet affiché de l'écran Bilan.
	val reportTab: StateFlow<ReportTab> = fReportTab

	// État des sauvegardes automatiques du PC (réglages) ; null sans dossier des données.
	val backupInfo: StateFlow<String?> = fBackupInfo

	/*
		Sauvegarde quotidienne du PC (sous-dossier « Sauvegardes PC » du dossier
		synchronisé) si celle du jour manque, ou tout de suite si elle est
		demandée. Rien en démonstration, sans dossier ou tant que le fichier
		n'est pas lu. En arrière-plan si une portée est fournie.
		inForce : « Sauvegarder maintenant » (réécrit celle du jour)
	*/
	fun backupIfDue(inForce: Boolean = false)
	{
		val vSpace  = inWorkspace.state.value													// espace de travail
		val vFolder = (vSpace.source as? Source.Folder)?.path ?: run { fBackupInfo.value = null; return }	// dossier des données
		if (vSpace.status == LoadStatus.Idle || vSpace.status == LoadStatus.Waiting) return
		val vFile   = inWorkspace.file																// données à sauvegarder
		val vRun    = {
			val vResult = fBackup.backup(vFolder, vFile, inForce)								// sauvegarde
			fBackupInfo.value = backupText(vFolder)
			if (inForce) showNotice(when (vResult)
			{
				is PcBackupResult.Done   -> "Sauvegarde enregistrée dans « $kPcBackupFolder »."
				PcBackupResult.Empty     -> "Rien à sauvegarder : aucun compte."
				is PcBackupResult.Failed -> "Sauvegarde impossible : ${vResult.message}"
			})
		}
		if (inScope != null) inScope.launch(Dispatchers.IO) { vRun() } else vRun()
	}

	/*
		Copie de sécurité des données actuelles du PC dans « Sauvegardes PC »
		avant leur remplacement par celles, plus récentes, d'un téléphone
		(premier échange) : patrimoineplus-pc-avant-synchro-<instant>.xlsx,
		jamais supprimée par la rotation. Rien sans dossier ni compte.
	*/
	private fun copyBeforeReplace()
	{
		val vFolder = (inWorkspace.state.value.source as? Source.Folder)?.path ?: return		// dossier des données
		if (inWorkspace.file.accounts.isEmpty()) return
		val vStamp  = java.time.LocalDateTime.now(inClock).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss"))	// instant
		val vTarget = fBackup.folder(vFolder).also { java.nio.file.Files.createDirectories(it) }.resolve("patrimoineplus-pc-avant-synchro-$vStamp.xlsx")	// copie
		inWorkspace.saveCopy(vTarget)?.let { showNotice("Copie de sécurité impossible : $it.") }
	}

	/*
		Texte de l'état des sauvegardes pour les réglages.
		inFolder : dossier des données
	*/
	private fun backupText(inFolder: Path): String
	{
		val vLast = fBackup.last(inFolder)														// dernière sauvegarde
		val vWhen = when (vLast)
		{
			null                -> "aucune pour l’instant"
			LocalDate.now(inClock) -> "la dernière aujourd’hui"
			else                -> "la dernière le ${fr.maubin.patrimoineplus.domain.format.formatFrenchDate(vLast)}"
		}																						// date de la dernière
		return "Chaque jour, une copie complète dans « $kPcBackupFolder » (dans le dossier des données) ; les $kPcBackupKept plus récentes sont gardées ; $vWhen."
	}

	// Fenêtre de mise à jour ; null sans.
	val update: StateFlow<UpdateUiState?> = fUpdate

	// Vrai quand l'appli doit se fermer pour laisser la nouvelle version la remplacer.
	val exitRequested: StateFlow<Boolean> = fExit

	// Version installée ; null si inconnue.
	val appVersion: String? get() = inUpdater?.version

	/*
		Vérification du lancement : propose la mise à jour s'il en existe une
		(version ignorée exclue). Sans effet si elle est désactivée dans les
		réglages, si la version installée est inconnue ou sans réseau.
	*/
	fun checkForUpdates()
	{
		val vUpdater = inUpdater ?: return												// mises à jour
		if (vUpdater.folder?.let { fr.maubin.patrimoineplus.desktop.update.cleanLeftover(it) } == true)
		{
			showNotice("La dernière mise à jour n’avait pas pu remplacer l’appli : elle va vous être reproposée.")
		}
		val vVersion = vUpdater.version ?: return										// version installée
		if (!fSettings.value.updates || inScope == null) return
		inScope.launch {
			findUpdate(vUpdater.source, vVersion, UpdatePlatform.WINDOWS, fSettings.value.ignored)?.let { fUpdate.value = updateState(it) }
		}
	}

	/*
		Vérification demandée depuis les réglages : propose la mise à jour,
		même ignorée, ou dit que l'appli est à jour ou que GitHub est
		injoignable.
	*/
	fun checkUpdatesNow()
	{
		val vUpdater = inUpdater ?: return												// mises à jour
		val vVersion = vUpdater.version ?: return showNotice("Version de l’appli inconnue : vérification impossible.")	// version installée
		val vScope   = inScope ?: return												// portée
		vScope.launch {
			when (val vCheck = checkUpdate(vUpdater.source, vVersion, UpdatePlatform.WINDOWS))
			{
				is UpdateCheck.Available -> fUpdate.value = updateState(vCheck.offer)
				UpdateCheck.UpToDate     -> showNotice("PatrimoinePlus est à jour (version $vVersion).")
				UpdateCheck.Unreachable  -> showNotice("Vérification impossible : GitHub est injoignable.")
			}
		}
	}

	/*
		État de la fenêtre pour une mise à jour : installation automatique si
		le dossier de l'appli est remplaçable, sinon téléchargement seul.
		inOffer : mise à jour
	*/
	private fun updateState(inOffer: UpdateOffer): UpdateUiState =
		if (inUpdater?.folder != null) UpdateUiState(inOffer)
		else UpdateUiState(inOffer, notice = "L’appli ne peut pas se remplacer elle-même ici (dossier protégé ou lancement hors du dossier portable) : le zip sera enregistré dans vos Téléchargements, à décompresser à la place de l’ancien dossier.", action = "Télécharger")

	/*
		Télécharge la mise à jour proposée, vérifie son empreinte puis, si le
		dossier est remplaçable, prépare la nouvelle version, lance le script
		de remplacement et demande la fermeture de l'appli (elle redémarre
		ensuite d'elle-même). Sinon, montre le zip téléchargé.
	*/
	fun startUpdate()
	{
		val vUpdater = inUpdater ?: return												// mises à jour
		val vState   = fUpdate.value ?: return											// fenêtre affichée
		val vScope   = inScope ?: return												// portée
		if (fDownload?.isActive == true) return
		fUpdate.value = vState.copy(progress = 0f, error = null)
		fDownload = vScope.launch {
			try
			{
				val vFile = downloadAsset(vState.offer.asset, vUpdater.download.resolve(vState.offer.asset.name).toFile()) { inProgress ->
					fUpdate.update { it?.copy(progress = inProgress) }
				}																		// zip vérifié
				val vFolder = vUpdater.folder												// dossier de l'appli
				if (vFolder != null)
				{
					withContext(Dispatchers.IO) { vUpdater.install(vFile, vFolder) }
					fExit.value = true
				}
				else
				{
					vUpdater.reveal(vFile)
					fUpdate.value = null
					showNotice("Mise à jour ${vState.offer.version} téléchargée : ${vFile.name}")
				}
			}
			catch (inCancel: CancellationException)
			{
				fUpdate.update { it?.copy(progress = null) }
				throw inCancel
			}
			catch (inError: Exception)
			{
				fUpdate.update { it?.copy(error = "La mise à jour a échoué : ${inError.message ?: "erreur inconnue"}.") }
			}
		}
	}

	/*
		Interrompt le téléchargement ; la fenêtre reste ouverte.
	*/
	fun cancelUpdate()
	{
		fDownload?.cancel()
		fDownload = null
		fUpdate.update { it?.copy(progress = null) }
	}

	/*
		Ferme la fenêtre ; la question reviendra au prochain lancement.
	*/
	fun postponeUpdate()
	{
		cancelUpdate()
		fUpdate.value = null
	}

	/*
		Ne plus proposer la version de la fenêtre (jusqu'à la suivante).
	*/
	fun ignoreUpdate()
	{
		val vVersion = fUpdate.value?.offer?.version ?: return							// version ignorée
		postponeUpdate()
		update(fSettings.value.copy(ignored = vVersion))
	}

	/*
		Active ou coupe la vérification au lancement.
		inOn : vrai pour vérifier
	*/
	fun setUpdates(inOn: Boolean) = update(fSettings.value.copy(updates = inOn))

	/*
		Affiche ou retire l'assistant (en haut du rail).
		inOn : vrai pour l'afficher
	*/
	fun setAssistant(inOn: Boolean) = update(fSettings.value.copy(assistant = inOn))

	/*
		Mode calme de l'assistant : yeux et clignements seulement, ni réactions
		ni bulle d'elle-même.
		inOn : vrai pour le mode calme
	*/
	fun setAssistantCalm(inOn: Boolean) = update(fSettings.value.copy(calm = inOn))

	/*
		Change l'onglet de l'écran Bilan.
		inTab : onglet
	*/
	fun showReportTab(inTab: ReportTab)
	{
		fReportTab.value = inTab
	}

	// Hypothèses de la projection ; null pour celles par défaut.
	val projection: StateFlow<ProjectionInput?> = fProjection

	// Budget prévisionnel mensuel, commun à toute la famille (fichier d'échange).
	val budget: StateFlow<Budget> = DerivedFlow(listOf(inWorkspace.state)) { inWorkspace.state.value.data.budget }

	// Objectifs sur le patrimoine de la vue affichée (fichier d'échange).
	val goals: StateFlow<Goals> = DerivedFlow(listOf(inWorkspace.state, fSettings)) { inWorkspace.state.value.data.goals[viewScope()] ?: Goals() }

	// Relevé de la banque en cours de rapprochement ; null sinon.
	val bank: StateFlow<BankSession?> = fBank

	init
	{
		if (fSettings.value.deviceId.isEmpty()) update(fSettings.value.copy(deviceId = UUID.randomUUID().toString()))	// identifiant de ce PC, tiré une fois
		inWorkspace.author = fr.maubin.patrimoineplus.data.sync.HistoryAuthor(fSettings.value.deviceId, fSettings.value.deviceName.ifBlank { fr.maubin.patrimoineplus.desktop.data.defaultPcName() })	// auteur des envois (historique)
		inWorkspace.open(fSettings.value.source, inScope)
		importLegacyPlans(fSettings.value.source)
		backupIfDue()
		refreshQuotesIfStale()
		refreshPeers()
		inScope?.launch {
			while (isActive)
			{
				delay(kDayCheckMillis)
				inWorkspace.refreshDay()
				backupIfDue()
				refreshQuotesIfStale()
				refreshPeers()
			}
		}
	}

	/*
		Ouvre la démonstration (sans synchronisation).
	*/
	fun openDemo() = guard("Passer en démonstration") { openSource(Source.Demo) }

	/*
		Ouvre un dossier des données.
		inPath : dossier
	*/
	fun openFolder(inPath: Path) = guard("Ouvrir un autre dossier") { openSource(Source.Folder(inPath)) }

	/*
		Ferme la source : retour à l'écran d'accueil.
	*/
	fun closeSource() = guard("Fermer la source") { openSource(Source.None) }

	/*
		Demande de fermeture de l'appli : les modifications en attente sont
		écrites ; si c'est impossible, la fermeture attend le choix de
		l'utilisateur (copie, fermer quand même, annuler).
		inOnExit : ferme l'appli
	*/
	fun requestExit(inOnExit: () -> Unit) = whenDiscarded {
		guard("Fermer l’appli") {
			val vWaiting = fPeers.untransmitted(inWorkspace.file)										// téléphones sans les dernières données
			if (vWaiting.isEmpty()) { fPeers.stop(); inOnExit() }
			else { fExitAction = inOnExit; fExitWait.value = ExitWait(vWaiting, false) }
		}
	}

	/*
		Fenêtre de fermeture en attente du téléphone : relit si les téléphones
		ont reçu les dernières données ; une fois transmises, « Transmis » puis
		fermeture (voir closeNow).
	*/
	fun checkExitWait()
	{
		val vWait = fExitWait.value ?: return														// attente en cours
		val vLeft = fPeers.untransmitted(inWorkspace.file)											// téléphones encore en attente
		fExitWait.value = vWait.copy(phones = vLeft.ifEmpty { vWait.phones }, done = vLeft.isEmpty())
	}

	/*
		Ferme l'appli sans attendre le téléphone (les modifications partiront
		à la prochaine ouverture) ou une fois les données transmises.
	*/
	fun closeNow()
	{
		val vExit = fExitAction ?: return															// fermeture retenue
		fExitAction    = null
		fExitWait.value = null
		fPeers.stop()
		vExit()
	}

	/*
		Annule la fermeture en attente du téléphone.
	*/
	fun cancelExit()
	{
		fExitAction    = null
		fExitWait.value = null
	}

	/*
		Relit le réseau du PC et démarre ou arrête l'écoute Wi-Fi (en tâche de
		fond : la lecture du réseau lance des commandes de Windows). Seulement
		si la synchronisation Wi-Fi est activée, sur un dossier de données
		(jamais en démonstration).
	*/
	fun refreshPeers()
	{
		val vScope = inScope ?: return													// portée (sans : tests, pas d'écoute)
		vScope.launch(Dispatchers.IO) { if (fSettings.value.wifiSync && workspace.value.source is Source.Folder) fPeers.refresh() else fPeers.stop() }
	}

	/*
		Exécute sur le fil de l'interface une lecture ou une modification des
		données demandée par le serveur Wi-Fi (fil d'arrière-plan) ; déjà sur
		ce fil, ou sans portée (tests), tout de suite.
		inBlock : action
	*/
	private fun <T> onUi(inBlock: () -> T): T
	{
		if (javax.swing.SwingUtilities.isEventDispatchThread()) return inBlock()			// déjà sur le fil de l'interface (retrait d'un téléphone…)
		val vDispatcher = inScope?.coroutineContext?.get(kotlin.coroutines.ContinuationInterceptor) ?: return inBlock()	// fil de l'interface
		return kotlinx.coroutines.runBlocking { withContext(vDispatcher) { inBlock() } }
	}

	/*
		Signale que la saisie du panneau ouvert diffère (ou non) de ce qui est
		enregistré.
		inDirty : saisie modifiée
	*/
	fun setPanelDirty(inDirty: Boolean)
	{
		fDirty.value = inDirty
	}

	/*
		Exécute une action qui fermerait le panneau de saisie (croix, Échap,
		autre panneau, autre écran, fermeture de l'appli) ; si la saisie est
		modifiée, l'action attend la confirmation de l'abandon.
		inAction : action
	*/
	fun whenDiscarded(inAction: () -> Unit)
	{
		if (fDirty.value) fDiscard.value = inAction else inAction()
	}

	/*
		Abandonne la saisie et exécute l'action en attente.
	*/
	fun confirmDiscard()
	{
		val vAction = fDiscard.value ?: return										// action en attente
		fDiscard.value = null
		fDirty.value   = false
		vAction()
	}

	/*
		Reprend la saisie : l'action en attente est oubliée.
	*/
	fun cancelDiscard()
	{
		fDiscard.value = null
	}

	/*
		Continue l'action retenue sans enregistrer les modifications.
	*/
	fun confirmPending()
	{
		val vAction = fPending.value ?: return										// action retenue
		fPending.value = null
		vAction.run()
	}

	/*
		Abandonne l'action retenue (les modifications restent à écrire).
	*/
	fun cancelPending()
	{
		fPending.value = null
	}

	/*
		Enregistre une copie des données du PC dans un classeur choisi.
		inPath : fichier
		Retour : null si écrit ; sinon la raison de l'échec
	*/
	fun saveCopy(inPath: Path): String? = inWorkspace.saveCopy(inPath)

	/*
		Change d'apparence.
		inAppearance : apparence
	*/
	fun setAppearance(inAppearance: ThemeMode) = update(fSettings.value.copy(appearance = inAppearance))

	/*
		Choisit le thème de couleurs (mémorisé).
		inTheme : thème
	*/
	fun setColorTheme(inTheme: ColorTheme) = update(fSettings.value.copy(colors = inTheme, palette = ""))

	/*
		Choisit un thème personnalisé (mémorisé sur ce PC).
		inId : thème
	*/
	fun setCustomTheme(inId: String) = update(fSettings.value.copy(palette = inId))

	/*
		Crée ou modifie un thème personnalisé ; un thème créé devient le thème
		choisi.
		inId     : thème modifié ; null pour en créer un
		inName   : nom
		inColors : couleurs tapées, dans l'ordre des rôles
	*/
	fun saveTheme(
		inId     : String?,
		inName   : String,
		inColors : List<String>
	): EditResult =
		edit { editor.saveTheme(it, inId, inName, inColors) }.also { inResult ->
			if (inResult is EditResult.Done && inId == null) inResult.id?.let(::setCustomTheme)
		}

	/*
		Supprime un thème personnalisé ; s'il était choisi, ce PC revient au
		thème Coloré.
		inId : thème
	*/
	fun deleteTheme(inId: String): EditResult =
		edit { editor.deleteTheme(it, inId) }.also { inResult ->
			if (inResult is EditResult.Done && fSettings.value.palette == inId) update(fSettings.value.copy(palette = "", colors = ColorTheme.COLORFUL))
		}

	private val fTour = MutableStateFlow<ActiveTour?>(null)						// visite guidée affichée

	// Visite guidée affichée ; null sans visite.
	val tour: StateFlow<ActiveTour?> = fTour

	/*
		Lance la visite d'une page à sa première venue (ni vue, ni passée, ni
		visites coupées) ; rien si une visite est déjà affichée, ni sous les
		tests automatiques (propriété patrimoineplus.tours=off).
		inKey : visite (nom de l'écran, ou kTourAccount)
	*/
	fun showTourIfNew(inKey: String)
	{
		val vSet = fSettings.value													// réglages
		if (vSet.toursOff || inKey in vSet.toursSeen || fTour.value != null || Tours.steps(inKey).isEmpty() || System.getProperty("patrimoineplus.tours") == "off") return
		fTour.value = ActiveTour(inKey, 0)
	}

	/*
		Change d'étape dans la visite affichée.
		inStep : étape
	*/
	fun setTourStep(inStep: Int)
	{
		fTour.value = fTour.value?.copy(step = inStep)
	}

	/*
		Visite terminée ou passée : elle est marquée vue (cette page seulement).
	*/
	fun finishTour()
	{
		fTour.value?.let { inTour -> update(fSettings.value.copy(toursSeen = fSettings.value.toursSeen + inTour.key)) }
		fTour.value = null
	}

	/*
		Coupe toutes les visites guidées (réactivables dans les réglages).
	*/
	fun stopAllTours()
	{
		finishTour()
		update(fSettings.value.copy(toursOff = true))
	}

	/*
		Réactive toutes les visites : chacune réapparaîtra à la prochaine venue
		sur sa page.
	*/
	fun resetTours() = update(fSettings.value.copy(toursSeen = emptySet(), toursOff = false))

	/*
		Revoit la visite d'une page tout de suite : ouvre la page (la vue d'un
		compte : le premier compte) et lance sa visite.
		inKey : visite
	*/
	fun replayTour(inKey: String)
	{
		when
		{
			inKey == kTourAccount -> workspace.value.data.accounts.firstOrNull { !it.archived }?.let { openAccount(it.id) } ?: return
			else                  -> Screen.entries.firstOrNull { it.name == inKey }?.let { show(it) } ?: return
		}
		fTour.value = ActiveTour(inKey, 0)
	}

	/*
		Profil de la vue affichée ; null pour la famille.
	*/
	fun viewProfile(): String? = scopeOf(fSettings.value.view, workspace.value.data.profiles)

	/*
		Données vues par la vue affichée (profil ou famille).
	*/
	fun viewData(): fr.maubin.patrimoineplus.data.DataSet = workspace.value.data.scoped(viewProfile())

	/*
		Vue affichée, telle qu'elle range les objectifs : identifiant du
		profil, ou kFamilyView.
	*/
	private fun viewScope(): String = viewProfile() ?: kFamilyView

	/*
		Change de vue (mémorisée) : profil, ou famille ; les objectifs sont
		ceux de la vue, le budget est celui de toute la famille.
		inProfile : profil ; null pour la famille
	*/
	fun setView(inProfile: String?)
	{
		update(fSettings.value.copy(view = inProfile ?: kFamilyView))
	}

	/*
		Ajoute un profil (membre de la famille).
		inName : nom
	*/
	fun addProfile(inName: String): EditResult = edit { editor.addProfile(it, inName) }

	/*
		Renomme un profil.
		inId   : profil
		inName : nouveau nom
	*/
	fun renameProfile(
		inId   : String,
		inName : String
	): EditResult = edit { editor.renameProfile(it, inId, inName) }

	/*
		Récapitulatif de la suppression d'un profil (comptes supprimés, parts
		retirées), à confirmer.
		inId : profil
	*/
	fun profileRemoval(inId: String): ProfileRemoval = profileRemoval(workspace.value.data, inId)

	/*
		Supprime un profil, avec ses comptes seuls et sa part des comptes
		partagés ; s'il était affiché, la vue revient au premier profil.
		inId : profil
	*/
	fun removeProfile(inId: String): EditResult =
		edit { editor.removeProfile(it, inId) }.also { inResult ->
			if (inResult is EditResult.Done && fSettings.value.view == inId) setView(workspace.value.data.profiles.firstOrNull()?.id)
		}

	/*
		Reprend dans le fichier d'échange le budget et les objectifs d'avant le
		format 8 (fichiers à côté des réglages), une seule fois : seulement si
		le fichier n'en a pas encore et qu'il a été lu sans erreur ni conflit.
		inSource : source ouverte
	*/
	private fun importLegacyPlans(inSource: Source)
	{
		val vState = inWorkspace.state.value													// données lues
		val vReady = vState.status is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Synced || vState.status is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Demo || vState.status is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Waiting	// lecture sans erreur ni conflit
		val vFile  = inWorkspace.file															// contenu courant
		if (!vReady || vFile.budget.isNotEmpty() || vFile.goals.isNotEmpty() || vFile.monthGoals.isNotEmpty()) return
		val vPlans = inConfig.legacyPlans(inSource, vState.data.profiles.map { it.id }) ?: return	// budget et objectifs d'avant
		val vResult = edit { inData -> EditResult.Done(vPlans.goals.entries.fold(inData.withBudget(vPlans.budget)) { inAcc, (inScope, inGoals) -> inAcc.withGoals(inScope, inGoals) }) }	// repris dans le fichier
		val vRead   = vState.status is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Synced		// fichier d'échange lu (absent : repris de nouveau quand il sera là)
		if (vResult is EditResult.Done && inSource is Source.Folder && vRead) inConfig.retireLegacyPlans(vPlans)	// la démonstration les relit à chaque ouverture
	}

	/*
		Active ou retire l'effet verre (mémorisé).
		inGlass : vrai pour l'effet verre
	*/
	fun setGlass(inGlass: Boolean) = update(fSettings.value.copy(glass = inGlass))

	private val fPhoto = MutableStateFlow(loadPhoto())								// photo de fond décodée ; null sans

	// Fond choisi, prêt à dessiner (couleur, ou photo floutée et voilée ; par défaut sinon).
	val backdrop: StateFlow<Backdrop> = DerivedFlow(listOf(fSettings, fPhoto)) {
		val vSet = fSettings.value																	// réglages
		Backdrop(
			color = if (vSet.background.startsWith("#")) parseBackdropColor(vSet.background) else null,
			photo = if (vSet.background == kPhotoBackground) fPhoto.value else null,
			blur  = vSet.blur / 100f,
			veil  = vSet.veil / 100f
		)
	}

	/*
		Choisit la couleur du fond (code « #RRGGBB ») ; null revient au fond par
		défaut. La photo éventuelle est oubliée.
		inCode : code de la couleur ; null pour le fond par défaut
	*/
	fun setBackgroundColor(inCode: String?)
	{
		val vColor = inCode?.let(::parseBackdropColor)													// couleur lue
		if (inCode != null && vColor == null) return showNotice("Couleur illisible : saisissez un code comme #E0E6EB.")
		removePhotoFile()
		update(fSettings.value.copy(background = vColor?.let(::backdropCode).orEmpty()))
	}

	/*
		Met une photo en fond : elle est copiée dans le dossier des réglages
		(l'original peut ensuite être déplacé), puis floutée et voilée selon
		les réglages. Une image illisible est refusée, avec un message.
		inPath : photo choisie
	*/
	fun setBackgroundPhoto(inPath: Path)
	{
		val vImage = readPhoto(inPath) ?: return showNotice("Image illisible : choisissez une photo JPEG ou PNG.")	// photo décodée
		runCatching {
			Files.createDirectories(inConfig.photoFile.parent)
			Files.copy(inPath, inConfig.photoFile, StandardCopyOption.REPLACE_EXISTING)
		}.onFailure { return showNotice("Copie de la photo impossible : ${it.message ?: "erreur inconnue"}.") }
		fPhoto.value = vImage
		update(fSettings.value.copy(background = kPhotoBackground))
	}

	/*
		Retire la photo de fond : retour au fond par défaut.
	*/
	fun removeBackgroundPhoto()
	{
		removePhotoFile()
		update(fSettings.value.copy(background = ""))
	}

	/*
		Règle le flou de la photo de fond.
		inBlur : intensité, de 0 à 100
	*/
	fun setBackgroundBlur(inBlur: Int) = update(fSettings.value.copy(blur = inBlur.coerceIn(0, 100)))

	/*
		Règle le voile de lisibilité sur la photo de fond.
		inVeil : intensité, de 0 à 100
	*/
	fun setBackgroundVeil(inVeil: Int) = update(fSettings.value.copy(veil = inVeil.coerceIn(0, 100)))

	/*
		Place la barre de navigation (pilules des pages).
		inPosition : haut, bas, gauche ou droite
	*/
	fun setNavPosition(inPosition: NavPosition) = update(fSettings.value.copy(nav = inPosition))

	/*
		Photo de fond mémorisée, décodée ; null sans photo ou si elle est illisible.
	*/
	private fun loadPhoto(): ImageBitmap? = if (inConfig.load().background == kPhotoBackground) readPhoto(inConfig.photoFile) else null

	/*
		Supprime la copie de la photo de fond.
	*/
	private fun removePhotoFile()
	{
		runCatching { Files.deleteIfExists(inConfig.photoFile) }
		fPhoto.value = null
	}

	/*
		Choisit la forme d'un diagramme de répartition (mémorisée pour lui seul).
		inKey : clé du diagramme
		inPie : vrai pour le cercle, faux pour la barre
	*/
	fun setPie(
		inKey : String,
		inPie : Boolean
	) = update(fSettings.value.copy(pies = if (inPie) fSettings.value.pies + inKey else fSettings.value.pies - inKey))

	/*
		Bascule le mode discret.
	*/
	fun toggleHidden() = update(fSettings.value.copy(hidden = !fSettings.value.hidden))

	/*
		Affiche un écran principal (ferme la vue d'un compte et le panneau).
		inScreen : écran
	*/
	fun show(inScreen: Screen) = whenDiscarded {
		fBank.value = null
		fNavigation.value = Navigation(inScreen)
		fPanel.value      = null
		fDirty.value      = false
	}

	/*
		Ouvre une rubrique des réglages (ferme le panneau).
		inSection : rubrique ; null pour revenir à la grille des tuiles
	*/
	fun openSettings(inSection: SettingsSection?) = whenDiscarded {
		fBank.value = null
		fNavigation.value = Navigation(Screen.SETTINGS, section = inSection)
		fPanel.value      = null
		fDirty.value      = false
	}

	/*
		Ouvre la vue d'un compte, sur le mois courant.
		inAccountId : compte
	*/
	fun openAccount(inAccountId: String) = whenDiscarded {
		fBank.value = null
		fNavigation.value = Navigation(Screen.DASHBOARD, inAccountId)
		fPanel.value      = null
		fDirty.value      = false
	}

	/*
		Change le mois affiché dans la vue d'un compte.
		inMonth : mois
	*/
	fun showMonth(inMonth: YearMonth)
	{
		fNavigation.value = fNavigation.value.copy(month = inMonth)
	}

	/*
		Retour : de la vue d'un compte vers le tableau de bord, d'une rubrique
		des réglages vers la grille des tuiles.
	*/
	fun back() = whenDiscarded {
		fBank.value = null
		fNavigation.value = Navigation(fNavigation.value.screen)
		fPanel.value      = null
		fDirty.value      = false
	}

	/*
		Date du jour.
	*/
	fun today(): LocalDate = LocalDate.now(inClock)

	/*
		Instant courant (ms), à l'horloge de l'appli.
	*/
	fun now(): Long = inClock.millis()

	/*
		Ouvre un panneau de saisie (remplace celui qui était ouvert), avec une
		saisie neuve.
		inPanel : panneau
	*/
	fun openPanel(inPanel: Panel) = whenDiscarded {
		fDirty.value = false
		val vToken = ++fTokens														// nouveau numéro d'ouverture
		fPanel.value = when (inPanel)
		{
			is Panel.Operation       -> inPanel.copy(token = vToken)
			is Panel.AccountSheet    -> inPanel.copy(token = vToken)
			is Panel.CategorySheet   -> inPanel.copy(token = vToken)
			is Panel.Statement       -> inPanel.copy(token = vToken)
			is Panel.Prices          -> inPanel.copy(token = vToken)
			is Panel.OpeningPosition -> inPanel.copy(token = vToken)
			is Panel.AssetSheet      -> inPanel.copy(token = vToken)
			is Panel.Purchase        -> inPanel.copy(token = vToken)
			is Panel.Sale            -> inPanel.copy(token = vToken)
			is Panel.Recurring       -> inPanel.copy(token = vToken)
			is Panel.ThemeSheet      -> inPanel.copy(token = vToken)
		}
	}

	/*
		Ouvre la saisie qui convient à une opération : achat ou vente d'un
		bien dans leur propre panneau, sinon le panneau d'opération.
		inTx : opération
	*/
	fun openTransaction(inTx: Transaction)
	{
		val vData = workspace.value.data											// données
		val vItem = propertyItems(vData.transactions, vData.accounts).firstOrNull { it.acquisition.id == inTx.id || it.disposal?.id == inTx.id }	// bien concerné
		when
		{
			inTx.kind == TransactionKind.ACQUISITION && vItem != null -> openPanel(Panel.Purchase(editPurchaseForm(vItem)))
			inTx.kind == TransactionKind.DISPOSAL && vItem != null    -> openPanel(Panel.Sale(editSaleForm(vItem)))
			inTx.kind == TransactionKind.OPENING                      -> inTx.postings.firstOrNull()?.let { openPanel(Panel.AccountSheet(it.accountId)) }
			else                                                      -> openPanel(Panel.Operation(editEntryForm(inTx, vData.categories)))
		}
	}

	/*
		Ferme le panneau de saisie.
	*/
	fun closePanel()
	{
		fPanel.value = null
		fDirty.value = false
	}

	/*
		Panneau de saisie d'une nouvelle opération, sur le compte affiché s'il y
		en a un (raccourci Ctrl+N, bouton « Nouvelle opération »).
	*/
	fun newOperation()
	{
		val vData = workspace.value.data											// données
		val vForm = newEntryForm(EntryData(vData.accounts.filterNot { it.archived || it.type.isProperty }, vData.categories, vData.assets, vData.prices, vData.transactions, loans = vData.loans), fNavigation.value.accountId, today())	// formulaire
		openPanel(Panel.Operation(vForm))
	}

	/*
		Ferme le panneau ouvert si ce qu'il modifie n'existe plus (supprimé sur
		le téléphone puis relu) : enregistrer recréerait l'élément. Un message
		le signale. À appeler après chaque changement des données.
	*/
	fun dropStalePanel()
	{
		val vData  = workspace.value.data											// données courantes
		val vStale = when (val vPanel = fPanel.value)								// élément disparu
		{
			null                     -> false
			is Panel.Operation       -> vPanel.form.id != null && vData.transactions.none { it.id == vPanel.form.id }
			is Panel.AccountSheet    -> vPanel.accountId != null && vData.accounts.none { it.id == vPanel.accountId }
			is Panel.CategorySheet   -> vPanel.categoryId != null && vData.categories.none { it.id == vPanel.categoryId }
			is Panel.Statement       -> vData.accounts.none { it.id == vPanel.accountId }
			is Panel.Prices          -> vData.accounts.none { it.id == vPanel.accountId }
			is Panel.OpeningPosition -> vData.accounts.none { it.id == vPanel.accountId }
			is Panel.AssetSheet      -> vData.assets.none { it.id == vPanel.assetId }
			is Panel.Purchase        -> vPanel.form.id != null && vData.transactions.none { it.id == vPanel.form.id }
			is Panel.Sale            -> vData.transactions.none { it.id == vPanel.form.purchaseId } || (vPanel.form.id != null && vData.transactions.none { it.id == vPanel.form.id })
			is Panel.Recurring       -> vPanel.form.id != null && vData.recurrences.none { it.id == vPanel.form.id }
			is Panel.ThemeSheet      -> vPanel.themeId != null && vData.themes.none { it.id == vPanel.themeId }
		}
		if (vStale)
		{
			fPanel.value  = null
			fNotice.value = "Saisie fermée : l’élément a été supprimé sur l’autre appareil."
		}
	}

	/*
		Fermer la fenêtre garde PatrimoinePlus dans la zone de notification
		(le téléphone peut toujours se synchroniser), ou ferme l'appli.
		inOn : vrai pour rester dans la zone de notification
	*/
	fun setTray(inOn: Boolean) = update(fSettings.value.copy(tray = inOn))

	/*
		Démarre PatrimoinePlus avec la session Windows, ou plus ; l'échec
		(appli lancée hors de son dossier) est signalé.
		inOn : vrai pour démarrer avec Windows
	*/
	fun setAutostart(inOn: Boolean)
	{
		val vError = inStartup(inOn)														// échec ; null si c'est fait
		if (vError != null) { showNotice("Démarrage avec Windows impossible : $vError."); return }
		update(fSettings.value.copy(autostart = inOn))
	}

	/*
		Active ou désactive la synchronisation Wi-Fi avec le téléphone
		(désactivée par défaut) ; désactivée, rien n'écoute sur le réseau.
		inOn : vrai pour l'activer
	*/
	fun setWifiSync(inOn: Boolean)
	{
		update(fSettings.value.copy(wifiSync = inOn))
		if (!inOn) fPeers.stop()
		refreshPeers()
	}

	/*
		Renomme ce PC (nom montré au téléphone) ; vide : nom de Windows.
		inName : nom
	*/
	fun setDeviceName(inName: String)
	{
		update(fSettings.value.copy(deviceName = inName.trim()))
		inWorkspace.author = fr.maubin.patrimoineplus.data.sync.HistoryAuthor(fSettings.value.deviceId, fSettings.value.deviceName.ifBlank { fr.maubin.patrimoineplus.desktop.data.defaultPcName() })
	}

	/*
		Récupère les cours si la dernière récupération réussie date de plus
		de quatre heures (au lancement, à l'ouverture d'un dossier, puis à
		chaque contrôle du jour).
	*/
	fun refreshQuotesIfStale()
	{
		val vLast = fSettings.value.quotesAt												// dernière récupération réussie
		if (vLast == null || inClock.millis() - vLast >= kQuotesStaleMillis) refreshQuotes(inManual = false)
	}

	/*
		Récupère les cours des titres (comme le téléphone) et les range dans le
		fichier d'échange : en arrière-plan, puis appliqués comme une saisie.
		Demandé à la main (« Actualiser les cours ») : le résultat est affiché.
		inManual : vrai si demandé par l'utilisateur
	*/
	fun refreshQuotes(inManual: Boolean = true)
	{
		val vSource = inQuotes ?: return													// source des cours
		val vScope  = inScope ?: return													// portée
		if (fQuoting.value || workspace.value.source !is Source.Folder) return
		val vStatus = workspace.value.status												// état de la synchronisation
		if (vStatus !is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Synced && vStatus !is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Pending)
		{
			if (inManual) showNotice("Cours non mis à jour : le fichier d’échange n’est pas à jour.")
			return
		}
		val vData   = workspace.value.data													// données au moment de la demande
		val vToday  = today()																// date du jour
		fQuoting.value = true
		vScope.launch {
			val vFetch = try { withContext(Dispatchers.IO) { fetchQuotes(vSource, vData, vToday) } } finally { fQuoting.value = false }	// cours récupérés
			if (vFetch.series.isNotEmpty() || vFetch.tickers.isNotEmpty()) edit { EditResult.Done(it.withQuotes(vFetch, inClock.millis())) }
			if (vFetch.outcome.error == null) update(fSettings.value.copy(quotesAt = inClock.millis()))
			if (inManual) showNotice(quoteMessage(vFetch.outcome))
		}
	}

	/*
		Résultat d'une récupération des cours, en clair.
		inOutcome : résultat
	*/
	private fun quoteMessage(inOutcome: QuoteOutcome): String =
		when
		{
			inOutcome.error != null                                   -> "Cours non mis à jour : ${inOutcome.error}."
			inOutcome.updated == 0 && inOutcome.unresolved.isEmpty() -> "Aucun titre à coter : saisissez d’abord un ordre d’achat."
			else                                                      -> "Cours mis à jour (${inOutcome.updated} titre(s))." +
				(if (inOutcome.unresolved.isEmpty()) "" else " Sans cotation automatique : ${inOutcome.unresolved.joinToString(", ")}.")
		}

	/*
		Montre un message ponctuel dans le bandeau (refus d'une action…).
		inMessage : message
	*/
	fun showNotice(inMessage: String)
	{
		fNotice.value = inMessage
	}

	/*
		Change les critères de la recherche.
		inQuery : critères
	*/
	fun setQuery(inQuery: SearchQuery)
	{
		fQuery.value = inQuery
	}

	/*
		Ouvre l'écran Recherche avec des critères (clic sur une case du
		tableau d'analyse).
		inQuery : critères
	*/
	fun openSearch(inQuery: SearchQuery)
	{
		fQuery.value = inQuery
		show(Screen.SEARCH)
	}

	/*
		Raccourci Ctrl+F : écran Recherche, curseur dans le champ de
		recherche.
	*/
	fun focusSearch()
	{
		show(Screen.SEARCH)
		fFocus.value++
	}

	/*
		Change la catégorie de plusieurs opérations (modification groupée).
		inIds        : opérations
		inCategoryId : nouvelle catégorie
		Retour       : null si fait ; sinon le motif du refus
	*/
	fun recategorize(
		inIds        : Collection<String>,
		inCategoryId : String
	): String? = (edit { editor.recategorize(it, inIds, inCategoryId) } as? EditResult.Refused)?.messages?.joinToString(" ")

	/*
		Supprime plusieurs opérations (un virement en entier).
		inIds  : opérations
		Retour : null si fait ; sinon le motif du refus
	*/
	fun deleteMany(inIds: Collection<String>): String? =
		(edit { editor.deleteTransactions(it, inIds) } as? EditResult.Refused)?.messages?.joinToString(" ")

	/*
		Ligne vide de la grille, à la date et sur le compte d'une ligne donnée
		(sinon aujourd'hui et le premier compte Courant).
		inAfter : ligne précédente ; null pour la première
	*/
	fun newBatchRow(inAfter: BatchRow?): BatchRow
	{
		val vAccounts = workspace.value.data.accounts.filterNot { it.archived || it.type.isProperty }	// comptes actifs
		val vDefault  = (vAccounts.firstOrNull { it.type == fr.maubin.patrimoineplus.domain.model.AccountType.CHECKING } ?: vAccounts.firstOrNull())?.id	// compte par défaut
		return BatchRow(++fRowKeys, inAfter?.date ?: fr.maubin.patrimoineplus.domain.format.formatFrenchDate(today()), inAfter?.accountId ?: vDefault)
	}

	/*
		Remplace les lignes de la grille.
		inRows : lignes
	*/
	fun setBatch(inRows: List<BatchRow>)
	{
		fBatch.value = inRows
	}

	/*
		Enregistre en une fois toutes les lignes non vides de la grille. Si une
		ligne est refusée, rien n'est enregistré et ses erreurs sont rendues.
		Retour : erreurs par ligne (clé -1 : refus général) ; vide si tout est enregistré
	*/
	fun saveBatch(): Map<Long, String>
	{
		val vData   = workspace.value.data											// données
		val vEntry  = EntryData(vData.accounts.filterNot { it.archived || it.type.isProperty }, vData.categories.filterNot { it.archived }, vData.assets, vData.prices, vData.transactions, loans = vData.loans)	// données de saisie
		val vRows   = fBatch.value.filterNot { it.isBlank }							// lignes remplies
		val vChecks = vRows.associate { it.key to checkBatchRow(it, vEntry) }			// contrôles
		val vErrors = vChecks.filterValues { it.error != null }.mapValues { it.value.error!! }	// lignes refusées
		if (vErrors.isNotEmpty() || vRows.isEmpty())
		{
			return vErrors
		}
		val vResult = edit { inFile ->
			vRows.fold<BatchRow, EditResult>(EditResult.Done(inFile)) { inSoFar, inRow ->
				when (inSoFar)
				{
					is EditResult.Done    -> editor.saveTransaction(inSoFar.file, buildEntry(vChecks.getValue(inRow.key).form!!, vEntry))
					is EditResult.Refused -> inSoFar
				}
			}
		}																			// résultat
		if (vResult is EditResult.Refused)
		{
			return mapOf(-1L to vResult.messages.joinToString(" "))
		}
		fBatch.value = listOf(newBatchRow(vRows.last()).copy(accountId = vRows.last().accountId))
		fNotice.value = "${vRows.size} opération(s) enregistrée(s)."
		return emptyMap()
	}

	/*
		Remplace le budget et l'enregistre ; les objectifs du mois en cours
		suivent (voir Workspace.applyDue).
		inBudget : budget
	*/
	fun setBudget(inBudget: Budget)
	{
		edit { EditResult.Done(it.withBudget(inBudget)) }
	}

	/*
		Remet les comptes dans l'ordre alphabétique (par type, puis par nom),
		en oubliant leur ordre manuel.
	*/
	fun sortAccountsByName()
	{
		edit { editor.sortAccountsByName(it) }
	}

	/*
		Remet les catégories d'une nature dans l'ordre alphabétique, en
		oubliant leur ordre manuel.
		inKind : nature
	*/
	fun sortCategoriesByName(inKind: CategoryKind)
	{
		edit { editor.sortCategoriesByName(it, inKind) }
	}

	/*
		Remplace les lignes du budget, sans toucher aux domaines ni aux comptes
		suivis.
		inLines : lignes
	*/
	fun setBudgetLines(inLines: List<BudgetLine>) = setBudget(budget.value.copy(lines = inLines))

	/*
		Range une catégorie de dépense dans un domaine du budget ; le domaine
		tiré de son nom (ou null) retire le choix.
		inCategoryId : catégorie
		inTheme      : domaine ; null pour revenir au domaine tiré du nom
	*/
	fun setBudgetDomain(
		inCategoryId : String,
		inTheme      : ExpenseTheme?
	)
	{
		val vName    = workspace.value.data.categories.firstOrNull { it.id == inCategoryId }?.name ?: return	// nom de la catégorie
		val vBudget  = budget.value																	// budget
		val vDomains = if (inTheme == null || inTheme == themeOfCategory(vName)) vBudget.domains - inCategoryId else vBudget.domains + (inCategoryId to inTheme)	// domaines choisis
		setBudget(vBudget.copy(domains = vDomains))
	}

	/*
		Fixe le montant prévu chaque mois pour une catégorie de dépense (ou le
		capital des crédits, kCapitalCategory) ; 0 retire la ligne.
		inCategoryId : catégorie
		inName       : nom affiché
		inAmount     : montant mensuel prévu, en centimes
	*/
	fun setPlanned(
		inCategoryId : String,
		inName       : String,
		inAmount     : Long
	) = setBudget(budget.value.withPlanned(inCategoryId, inName, inAmount))

	/*
		Rattache une ancienne dépense libre du budget à une catégorie : son
		montant s'ajoute au montant prévu de la catégorie.
		inLineId     : ligne libre
		inCategoryId : catégorie de dépense
	*/
	fun attachBudgetLine(
		inLineId     : String,
		inCategoryId : String
	)
	{
		val vBudget = budget.value																// budget
		setBudget(vBudget.copy(lines = vBudget.lines.map { if (it.id == inLineId) it.copy(categoryId = inCategoryId, theme = null) else it }).normalized(workspace.value.data.categories))
	}

	/*
		Crée les catégories de dépense conseillées qui manquent (Assurances,
		Restaurants, Vacances…), chacune rangée dans son groupe d'après son nom.
	*/
	fun addSuggestedCategories()
	{
		missingSuggestions(workspace.value.data.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.name }).forEach { inSuggested ->
			edit { editor.createCategory(it, inSuggested.name, inSuggested.icon, CategoryKind.EXPENSE) }
		}
	}

	/*
		Choisit les comptes suivis par le budget (réel du budget et des
		objectifs du mois) ; vide pour revenir au choix par défaut (comptes
		courants joints).
		inAccountIds : comptes, dans l'ordre des comptes
	*/
	fun setBudgetAccounts(inAccountIds: List<String>) = setBudget(budget.value.copy(accounts = inAccountIds))

	/*
		Remplace les objectifs et les enregistre sur le PC.
		inGoals : objectifs
	*/
	fun setGoals(inGoals: Goals)
	{
		edit { EditResult.Done(it.withGoals(viewScope(), inGoals)) }
	}

	/*
		Change les hypothèses de la projection.
		inInput : hypothèses ; null pour revenir à celles par défaut
	*/
	fun setProjection(inInput: ProjectionInput?)
	{
		fProjection.value = inInput
	}

	/*
		Écrit le bilan d'une année en PDF.
		inYear : année
		inPath : fichier
		Retour : null si écrit ; sinon la raison de l'échec
	*/
	fun exportReport(
		inYear : Int,
		inPath : Path
	): String?
	{
		val vReport = buildAnnualReport(workspace.value.data, inYear, today())		// bilan
		return runCatching { Files.write(inPath, annualReportPdf(vReport, today())) }
			.fold({ fNotice.value = "Bilan $inYear enregistré : $inPath"; null }, { it.message ?: "erreur inconnue" })
	}

	/*
		Lit un relevé exporté par la banque et ouvre son rapprochement avec un
		compte ; un fichier refusé est signalé dans le bandeau.
		inAccountId : compte rapproché
		inPath      : fichier du relevé
	*/
	fun openBankStatement(
		inAccountId : String,
		inPath      : Path
	)
	{
		val vRead = runCatching { readBankCsv(Files.readAllBytes(inPath)) }
			.getOrElse { BankRead.Invalid("Lecture impossible : ${it.message}") }	// relevé lu
		when (vRead)
		{
			is BankRead.Valid   ->
			{
				fBank.value       = BankSession(inAccountId, inPath.fileName.toString(), vRead.lines, vRead.skipped)
				fNavigation.value = Navigation(Screen.DASHBOARD, inAccountId)
				fPanel.value      = null
			}
			is BankRead.Invalid -> fNotice.value = "Relevé refusé : ${vRead.message}"
		}
	}

	/*
		Ferme le rapprochement (retour à la vue du compte).
	*/
	fun closeBankStatement()
	{
		fBank.value = null
	}

	/*
		Crée en une fois les opérations retenues d'un rapprochement ; si l'une
		est refusée, rien n'est créé.
		inForms : saisies à créer
		Retour  : null si tout est créé ; sinon le motif du refus
	*/
	fun createFromBank(inForms: List<EntryForm>): String?
	{
		val vData  = workspace.value.data											// données
		val vEntry = EntryData(vData.accounts.filterNot { it.archived || it.type.isProperty }, vData.categories, vData.assets, vData.prices, vData.transactions, loans = vData.loans)	// données de saisie
		inForms.firstNotNullOfOrNull { inForm -> checkEntry(inForm, vEntry.withReferences(inForm, vData.accounts, vData.categories)).let { if (it.isEmpty) null else "« ${inForm.label} » : ${listOfNotNull(it.general, it.amount, it.account, it.category, it.label).joinToString(" ")}" } }
			?.let { return it }
		val vResult = edit { inFile ->
			inForms.fold<EntryForm, EditResult>(EditResult.Done(inFile)) { inSoFar, inForm ->
				when (inSoFar)
				{
					is EditResult.Done    -> editor.saveTransaction(inSoFar.file, buildEntry(inForm, vEntry.withReferences(inForm, vData.accounts, vData.categories)))
					is EditResult.Refused -> inSoFar
				}
			}
		}																			// résultat
		return (vResult as? EditResult.Refused)?.messages?.joinToString(" ")
	}

	/*
		Efface le message ponctuel du bandeau.
	*/
	fun clearNotice()
	{
		fNotice.value = null
	}

	/*
		Applique une modification des données (voir DataEditor) ; refusée, rien
		ne change.
		inChange : modification
	*/
	fun edit(inChange: (BackupFile) -> EditResult): EditResult = inWorkspace.edit(inChange)

	/*
		Contenu complet courant des données (lectures du moteur : solde initial,
		nombre d'opérations, usage d'une catégorie).
	*/
	fun currentFile(): BackupFile = inWorkspace.file

	/*
		Tranche un conflit de synchronisation.
		inKeepLocal : vrai pour garder les données du PC
	*/
	fun resolveConflict(inKeepLocal: Boolean) = inWorkspace.resolve(inKeepLocal)

	/*
		Tranche les éléments en conflit d'une fusion.
		inChoices : version gardée pour chaque élément, par clé
	*/
	fun resolveItems(inChoices: Map<String, fr.maubin.patrimoineplus.data.sync.MergeSide>) = inWorkspace.resolveItems(inChoices)

	/*
		Écrit tout de suite les modifications en attente ; vrai si plus rien
		n'est en attente.
	*/
	fun flush(): Boolean = inWorkspace.flush()

	/*
		Exécute une action qui quitte les données courantes (fermeture,
		changement de source) si plus aucune modification n'est en attente ;
		sinon la retient et demande à l'utilisateur.
		inLabel  : action, en clair
		inAction : action
	*/
	private fun guard(
		inLabel  : String,
		inAction : () -> Unit
	)
	{
		if (inWorkspace.flush())
		{
			inAction()
			return
		}
		fPending.value = PendingAction(inLabel, statusText(), inAction)
	}

	/*
		État de la synchronisation, en clair (fenêtre des modifications non écrites).
	*/
	private fun statusText(): String =
		when (val vStatus = workspace.value.status)
		{
			is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Conflict    -> "Un conflit attend votre choix."
			is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Items       -> "Des éléments modifiés des deux côtés attendent votre choix."
			is fr.maubin.patrimoineplus.desktop.data.LoadStatus.Invalid     -> "Le fichier d’échange est refusé : ${vStatus.message}"
			is fr.maubin.patrimoineplus.desktop.data.LoadStatus.WriteFailed -> "L’écriture a échoué : ${vStatus.message}"
			else                                                             -> "Le fichier d’échange n’a pas pu être écrit."
		}

	/*
		Ouvre une source, la mémorise et revient au tableau de bord ; le budget
		et les objectifs sont ceux de son fichier (ceux d'avant le format 8 y
		sont repris).
		inSource : source
	*/
	private fun openSource(inSource: Source)
	{
		if (inSource != fSettings.value.source) fPeers.forgetBases()				// versions communes propres à l'ancien dossier
		fBank.value = null
		update(fSettings.value.copy(source = inSource))
		fProjection.value = null													// hypothèses de l'autre source
		fBatch.value      = emptyList()												// lignes saisies sur les comptes de l'autre source
		fQuery.value      = SearchQuery()											// critères sur les comptes de l'autre source
		inWorkspace.open(inSource, inScope)
		importLegacyPlans(inSource)
		refreshQuotesIfStale()
		refreshPeers()
		fNavigation.value = Navigation()
		fPanel.value      = null
		backupIfDue()
	}

	/*
		Applique et mémorise des réglages.
		inSettings : réglages
	*/
	private fun update(inSettings: DesktopSettings)
	{
		fSettings.value = inSettings
		runCatching { inConfig.save(inSettings) }
	}
}

/*
	Visite guidée affichée.
	key  : visite (nom de l'écran, ou kTourAccount)
	step : étape affichée
*/
data class ActiveTour(
	val key  : String,
	val step : Int
)

const val kPhotoBackground = "photo"												// réglage du fond : la photo copiée
private const val kPhotoMax   = 1600												// plus grand côté gardé d'une photo de fond (mémoire)

/*
	Lit une photo et la réduit à 1 600 pixels au plus de côté (le fond est
	flouté : la pleine définition ne servirait à rien) ; null si elle est
	illisible.
	inPath : fichier de la photo
*/
fun readPhoto(inPath: Path): ImageBitmap?
{
	val vImage = runCatching { javax.imageio.ImageIO.read(inPath.toFile()) }.getOrNull() ?: return null	// image lue
	val vScale = minOf(1.0, kPhotoMax.toDouble() / maxOf(vImage.width, vImage.height))					// réduction
	if (vScale >= 1.0) return vImage.toComposeImageBitmap()
	val vW     = maxOf(1, (vImage.width * vScale).toInt())														// largeur réduite
	val vH     = maxOf(1, (vImage.height * vScale).toInt())														// hauteur réduite
	val vSmall = java.awt.image.BufferedImage(vW, vH, java.awt.image.BufferedImage.TYPE_INT_RGB)				// image réduite
	vSmall.createGraphics().apply {
		setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
		drawImage(vImage, 0, 0, vW, vH, null)
		dispose()
	}
	return vSmall.toComposeImageBitmap()
}
