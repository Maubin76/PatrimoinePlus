package fr.maubin.patrimoineplus.ui.budget

import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.domain.model.TransactionKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.YearMonth
import fr.maubin.patrimoineplus.domain.model.Account
import fr.maubin.patrimoineplus.domain.model.Ownership
import fr.maubin.patrimoineplus.domain.model.Profile
import fr.maubin.patrimoineplus.domain.model.Transaction

private val kJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }	// format du fichier du budget

/*
	Rubrique d'une ligne de budget.
	label : titre de la rubrique
*/
enum class BudgetSection(val label: String)
{
	INCOME("Entrées"),															// salaire, autres revenus
	EXPENSE("Dépenses"),														// dépenses par type
	INVESTMENT("Investissements")												// versements vers l'épargne et la bourse
}

/*
	Thème d'une dépense du budget : regroupe les dépenses dans le schéma, et
	donne leur réel du mois par les catégories d'opérations qui lui
	correspondent (voir themeOfCategory).
	label : nom affiché
*/
enum class ExpenseTheme(val label: String)
{
	DAILY("Vie quotidienne"),														// alimentation, santé… : toutes les autres catégories
	PLEASURE("Plaisirs"),															// catégorie « Plaisir(s) », « Loisir(s) » ou « Sortie(s) »
	SUBSCRIPTIONS("Abonnements"),													// catégorie « Abonnements »
	TRANSPORT("Transports"),														// catégorie « Transport(s) »
	HOUSING("Logement"),															// catégorie « Logement »
	CREDIT("Crédit")																// catégorie « Crédit », « Prêt » ou « Emprunt »
}

/*
	Thème d'une catégorie de dépense, d'après son nom (sans accents ni
	majuscules, singulier ou pluriel) : Logement, Transport(s), Abonnement(s),
	Crédit / Prêt / Emprunt, Plaisir(s) / Loisir(s) / Sortie(s) ; toute autre
	catégorie relève de la vie quotidienne.
	inName : nom de la catégorie
*/
fun themeOfCategory(inName: String): ExpenseTheme
{
	val vKey   = java.text.Normalizer.normalize(inName.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")	// nom sans accents
	val vFirst = vKey.split(Regex("[^a-z]+")).firstOrNull { it.isNotEmpty() }.orEmpty()	// premier mot
	val vLoan  = vFirst in setOf("credit", "credits", "pret", "prets", "emprunt", "emprunts") && !Regex("^pret[^a-z]+a[^a-z]+porter").containsMatchIn(vKey)	// crédit, prêt, emprunt (pas « prêt-à-porter »)
	return when
	{
		vKey.startsWith("logement")                                                     -> ExpenseTheme.HOUSING
		vKey.startsWith("transport")                                                    -> ExpenseTheme.TRANSPORT
		vKey.startsWith("abonnement")                                                   -> ExpenseTheme.SUBSCRIPTIONS
		vLoan                                                                           -> ExpenseTheme.CREDIT
		vFirst in setOf("plaisir", "plaisirs", "loisir", "loisirs", "sortie", "sorties") -> ExpenseTheme.PLEASURE
		else                                                                            -> ExpenseTheme.DAILY
	}
}

/*
	Ligne du budget prévisionnel mensuel.
	id         : identifiant
	section    : rubrique
	name       : nom libre
	amount     : montant mensuel prévu, en centimes (positif)
	categoryId : catégorie suivie (entrées) pour comparer au réel ; null sinon.
	             Ancien budget : catégorie d'une dépense, qui en donne le thème
	accountId  : compte suivi (investissements : versements reçus) ; null sinon
	theme      : thème d'une dépense ; null pour une entrée, un investissement,
	             ou une dépense d'un ancien budget (thème tiré de sa catégorie)
	profileId  : membre de la famille d'un investissement ; null : celui du
	             compte suivi (premier propriétaire), ou aucun
*/
@Serializable
data class BudgetLine(
	val id         : String,
	val section    : BudgetSection,
	val name       : String,
	val amount     : Long,
	val categoryId : String? = null,
	val accountId  : String? = null,
	val theme      : ExpenseTheme? = null,
	val profileId  : String?       = null
)

/*
	Budget prévisionnel mensuel, commun à toute la famille (fichier d'échange) :
	un mois type, qui s'applique à chaque mois.
	lines    : lignes, dans l'ordre de saisie
	domains  : domaine choisi pour une catégorie de dépense, par identifiant de
	           catégorie ; une catégorie absente prend le domaine tiré de son nom
	accounts : comptes dont le réel est suivi (dépenses, entrées, épargne du
	           mois), comptés en entier ; vide : choix par défaut (voir budgetScope)
*/
@Serializable
data class Budget(
	val lines    : List<BudgetLine>          = emptyList(),
	val domains  : Map<String, ExpenseTheme> = emptyMap(),
	val accounts : List<String>              = emptyList()
)
{
	/*
		Domaine d'une catégorie de dépense : celui choisi, sinon celui tiré de
		son nom.
		inCategoryId : identifiant de la catégorie
		inName       : nom de la catégorie
	*/
	fun themeOf(
		inCategoryId : String,
		inName       : String
	): ExpenseTheme = domains[inCategoryId] ?: themeOfCategory(inName)

	/*
		Total prévu d'une rubrique.
		inSection : rubrique
	*/
	fun total(inSection: BudgetSection): Long = lines.filter { it.section == inSection }.sumOf { it.amount }

	// Reste prévu : entrées − dépenses − investissements (négatif = déficit).
	val remaining: Long get() = total(BudgetSection.INCOME) - total(BudgetSection.EXPENSE) - total(BudgetSection.INVESTMENT)

	// Comptes suivis en investissement (leurs versements y sont comptés, pas dans le thème Crédit).
	val trackedAccounts: Set<String> get() = lines.filter { it.section == BudgetSection.INVESTMENT }.mapNotNull { it.accountId }.toSet()
}

/*
	Comptes dont le budget suit le réel.
	accounts : identifiants des comptes suivis ; null : tous les comptes
	chosen   : vrai si l'utilisateur les a choisis ; faux pour le choix par défaut
*/
data class BudgetScope(
	val accounts : Set<String>?,
	val chosen   : Boolean
)
{
	/*
		Vrai si une opération touche un compte suivi.
		inTx : opération
	*/
	fun covers(inTx: Transaction): Boolean = accounts == null || inTx.postings.any { it.accountId in accounts }

	/*
		Montant d'une opération compté dans sa catégorie, limité aux comptes
		suivis (en entier, quelle que soit la part détenue).
		inTx : opération
	*/
	fun categoryAmount(inTx: Transaction): Long =
		if (accounts == null) inTx.categoryAmount()
		else inTx.postings.map { it.accountId }.distinct().filter { it in accounts }.sumOf { inTx.categoryAmount(it) }
}

/*
	Comptes suivis par le budget : ceux choisis (encore existants) ; par
	défaut, les comptes courants joints (au moins deux propriétaires, non
	archivés) ; sans compte joint, tous les comptes.
	inBudget   : budget
	inAccounts : comptes
*/
fun budgetScope(
	inBudget   : Budget,
	inAccounts : List<Account>
): BudgetScope
{
	val vKnown  = inAccounts.map { it.id }.toSet()										// comptes existants
	val vChosen = inBudget.accounts.filter { it in vKnown }.toSet()					// comptes choisis
	if (vChosen.isNotEmpty()) return BudgetScope(vChosen, true)
	val vJoint  = inAccounts.filter { it.type == AccountType.CHECKING && !it.archived && it.owners.size > 1 }.map { it.id }.toSet()	// comptes courants joints
	return BudgetScope(vJoint.ifEmpty { null }, false)
}

/*
	Budget en texte (fichier du PC).
	inBudget : budget
*/
fun encodeBudget(inBudget: Budget): String = kJson.encodeToString(Budget.serializer(), inBudget)

/*
	Budget lu d'un texte ; vide s'il est illisible.
	inText : contenu du fichier
*/
fun decodeBudget(inText: String): Budget = runCatching { kJson.decodeFromString(Budget.serializer(), inText) }.getOrDefault(Budget())

/*
	Ligne du budget comparée au réel d'un mois.
	line   : ligne
	actual : réel du mois ; null pour une ligne non suivie, et pour une
	         dépense (son réel est celui de son thème, voir ThemeView)
	theme  : thème d'une dépense ; null pour une entrée ou un investissement
*/
data class BudgetLineView(
	val line   : BudgetLine,
	val actual : Long?,
	val theme  : ExpenseTheme? = null
)
{
	// Écart réel − prévu ; null pour une ligne non suivie.
	val gap: Long? get() = actual?.let { it - line.amount }
}

/*
	Thème de dépenses du budget comparé au réel du mois.
	theme  : thème
	lines  : lignes de dépense du thème, dans l'ordre de saisie
	actual : dépenses nettes du mois des catégories du thème (remboursements déduits)
*/
data class ThemeView(
	val theme  : ExpenseTheme,
	val lines  : List<BudgetLineView>,
	val actual : Long
)
{
	// Total prévu du thème.
	val planned: Long get() = lines.sumOf { it.line.amount }

	// Écart réel − prévu.
	val gap: Long get() = actual - planned
}

/*
	Budget comparé au réel d'un mois.
	month    : mois comparé
	lines    : lignes, avec leur réel
	budget   : budget
	themes   : thèmes de dépenses qui ont au moins une ligne, dans l'ordre des thèmes
*/
data class BudgetView(
	val month  : YearMonth,
	val lines  : List<BudgetLineView>,
	val budget : Budget,
	val themes : List<ThemeView> = emptyList()
)
{
	/*
		Lignes d'une rubrique.
		inSection : rubrique
	*/
	fun section(inSection: BudgetSection): List<BudgetLineView> = lines.filter { it.line.section == inSection }

	/*
		Réel d'une rubrique (lignes suivies seulement).
		inSection : rubrique
	*/
	fun actualTotal(inSection: BudgetSection): Long =
		if (inSection == BudgetSection.EXPENSE) themes.sumOf { it.actual } else section(inSection).sumOf { it.actual ?: 0L }

	// Reste réel des lignes suivies.
	val actualRemaining: Long get() = actualTotal(BudgetSection.INCOME) - actualTotal(BudgetSection.EXPENSE) - actualTotal(BudgetSection.INVESTMENT)
}

/*
	Compare chaque ligne au réel d'un mois : entrées par leur catégorie
	(comptes suivis), dépenses par thème (catégories du thème, comptes suivis,
	remboursements déduits ; le thème Crédit compte aussi le capital
	remboursé, virements vers un compte Crédit), investissements par
	les versements reçus sur leur compte (virements entrants moins sortants,
	achats de biens pour un compte Immobilier ou Collection,
	opérations à venir comprises dans le mois). Fonction pure.
	inBudget : budget
	inData   : données
	inMonth  : mois comparé
*/
fun compareBudget(
	inBudget : Budget,
	inData   : DataSet,
	inMonth  : YearMonth
): BudgetView
{
	val vMonthTxs = inData.transactions.filter { YearMonth.from(it.date) == inMonth }	// opérations du mois
	val vKinds    = inData.categories.associate { it.id to it.kind }					// nature des catégories
	val vNames    = inData.categories.associate { it.id to it.name }					// nom des catégories
	val vScope    = budgetScope(inBudget, inData.accounts)								// comptes suivis
	val vThemeOf  = { inLine: BudgetLine -> inLine.theme ?: inLine.categoryId?.let { inId -> vNames[inId]?.let { inBudget.themeOf(inId, it) } } ?: ExpenseTheme.DAILY }	// thème d'une dépense
	val vActual   = { inLine: BudgetLine ->
		when
		{
			inLine.section == BudgetSection.EXPENSE                                   -> null
			inLine.section == BudgetSection.INCOME && inLine.categoryId != null ->
			{
				val vSign = if (vKinds[inLine.categoryId] == CategoryKind.EXPENSE) -1L else 1L	// une dépense compte en positif
				vSign * vMonthTxs.filter { it.hasCategory && it.categoryId == inLine.categoryId && vScope.covers(it) }.sumOf { vScope.categoryAmount(it) }
			}
			inLine.section == BudgetSection.INVESTMENT && inLine.accountId != null ->
				vMonthTxs.filter { it.kind == TransactionKind.TRANSFER || it.kind == TransactionKind.ACQUISITION }.sumOf { inTx -> inTx.postings.filter { it.accountId == inLine.accountId }.sumOf { it.amountCents } }
			else -> null
		}
	}																				// réel d'une ligne
	val vViews  = inBudget.lines.map { BudgetLineView(it, vActual(it), if (it.section == BudgetSection.EXPENSE) vThemeOf(it) else null) }	// lignes comparées
	val vSpent  = themeSpending(inData, inMonth, inBudget)								// dépenses nettes du mois par thème
	val vThemes = ExpenseTheme.entries.mapNotNull { inTheme ->
		vViews.filter { it.theme == inTheme }.takeIf { it.isNotEmpty() }?.let { ThemeView(inTheme, it, vSpent[inTheme] ?: 0L) }
	}																				// thèmes du budget
	return BudgetView(inMonth, vViews, inBudget, vThemes)
}

/*
	Dépense d'un mois dans une catégorie (détail d'un domaine).
	categoryId : catégorie ; null pour le capital remboursé des crédits
	name       : nom affiché
	amount     : dépenses nettes du mois (remboursements déduits)
*/
data class CategorySpend(
	val categoryId : String?,
	val name       : String,
	val amount     : Long
)

const val kRepaidCapital = "Capital remboursé"									// ligne du capital remboursé dans le détail du domaine Crédit

/*
	Dépenses nettes d'un mois par domaine et par catégorie (remboursements
	déduits), sur les comptes suivis par le budget, chaque catégorie rangée
	dans son domaine (choisi, sinon tiré de son nom) ; le domaine Crédit
	compte aussi le capital remboursé sur les comptes Crédit qui ne sont pas
	suivis en investissement (ligne « Capital remboursé »). Catégories de la
	plus forte à la plus faible.
	inData   : données
	inMonth  : mois
	inBudget : budget (domaines, comptes suivis, comptes suivis en investissement)
*/
fun themeDetails(
	inData   : DataSet,
	inMonth  : YearMonth,
	inBudget : Budget = Budget()
): Map<ExpenseTheme, List<CategorySpend>>
{
	val vMonthTxs = inData.transactions.filter { YearMonth.from(it.date) == inMonth }	// opérations du mois
	val vScope    = budgetScope(inBudget, inData.accounts)								// comptes suivis
	val vExpense  = inData.categories.filter { it.kind == CategoryKind.EXPENSE }.associateBy { it.id }	// catégories de dépense
	val vTracked  = inBudget.trackedAccounts											// comptes suivis en investissement
	val vDetails  = vMonthTxs
		.filter { it.hasCategory && it.categoryId in vExpense && vScope.covers(it) }
		.groupBy { it.categoryId!! }
		.map { (inId, inTxs) -> CategorySpend(inId, vExpense.getValue(inId).name, -inTxs.sumOf { vScope.categoryAmount(it) }) }
		.filter { it.amount != 0L }
		.groupBy { inBudget.themeOf(it.categoryId!!, it.name) }
		.mapValues { (_, inList) -> inList.sortedByDescending { it.amount } }
		.toMutableMap()																// dépenses nettes par domaine et catégorie
	val vLoans    = inData.accounts.filter { it.type == AccountType.LOAN }.map { it.id }.toSet()	// comptes Crédit
	val vRepaid   = vMonthTxs
		.filter { (it.kind == TransactionKind.TRANSFER || it.kind == TransactionKind.LOAN_PAYMENT) && vScope.covers(it) }
		.sumOf { inTx -> inTx.postings.filter { it.accountId in vLoans && it.accountId !in vTracked && it.amountCents > 0 }.sumOf { it.amountCents } }	// capital remboursé dans le mois
	if (vRepaid != 0L) vDetails[ExpenseTheme.CREDIT] = (vDetails[ExpenseTheme.CREDIT].orEmpty() + CategorySpend(null, kRepaidCapital, vRepaid)).sortedByDescending { it.amount }
	return vDetails
}

/*
	Dépenses nettes d'un mois par domaine (somme du détail par catégorie,
	voir themeDetails). Partagé par le budget et les objectifs du mois.
	inData   : données
	inMonth  : mois
	inBudget : budget (domaines, comptes suivis)
*/
fun themeSpending(
	inData   : DataSet,
	inMonth  : YearMonth,
	inBudget : Budget = Budget()
): Map<ExpenseTheme, Long> = themeDetails(inData, inMonth, inBudget).mapValues { (_, inList) -> inList.sumOf { it.amount } }

/*
	Flux d'un diagramme de cashflow.
	name   : nom affiché
	amount : montant (positif)
	kind   : rubrique ; null pour le reste ou le déficit
*/
data class CashFlow(
	val name   : String,
	val amount : Long,
	val kind   : BudgetSection?
)

/*
	Thème des sorties : un nœud du schéma, puis le détail de ses lignes.
	name   : nom du thème
	kind   : rubrique (investissements ou dépenses) ; null pour le reste
	items  : lignes du thème, de la plus forte à la plus faible ; vide si le
	         thème n'a qu'une ligne du même nom (pas de détail à montrer)
	amount : total du thème
*/
data class CashGroup(
	val name   : String,
	val kind   : BudgetSection?,
	val items  : List<CashFlow>,
	val amount : Long
)

/*
	Diagramme de cashflow sur quatre colonnes : entrées (et déficit s'il
	faut équilibrer) → total du mois → thèmes des sorties (investissements
	d'abord, puis dépenses de la plus forte à la plus faible, puis reste) →
	détail de chaque thème.
	sources : flux entrants
	groups  : thèmes des sorties, dans l'ordre du schéma
	total   : montant qui traverse le budget
	deficit : vrai si les sorties dépassent les entrées
*/
data class CashFlowDiagram(
	val sources : List<CashFlow>,
	val groups  : List<CashGroup>,
	val total   : Long,
	val deficit : Boolean
)
{
	// Sorties à plat (détail des thèmes, ou thème seul), dans l'ordre du schéma.
	val outputs: List<CashFlow> get() = groups.flatMap { inGroup -> inGroup.items.ifEmpty { listOf(CashFlow(inGroup.name, inGroup.amount, inGroup.kind)) } }
}

/*
	Membre de la famille d'une ligne d'investissement : celui choisi, sinon
	le titulaire principal du compte suivi (plus grande part, puis ordre des
	profils), sinon le premier profil ; null sans profils.
	inLine     : ligne du budget
	inAccounts : comptes
	inProfiles : profils, dans l'ordre
*/
fun investmentMember(
	inLine     : BudgetLine,
	inAccounts : List<Account>,
	inProfiles : List<Profile>
): String?
{
	val vIds    = inProfiles.map { it.id }												// profils connus
	val vChosen = inLine.profileId?.takeIf { it in vIds }								// membre choisi
	val vHolder = inAccounts.firstOrNull { it.id == inLine.accountId }?.owners
		?.filter { it.profileId in vIds }
		?.sortedWith(compareByDescending<Ownership> { it.percent }.thenBy { vIds.indexOf(it.profileId) })
		?.firstOrNull()?.profileId														// titulaire principal du compte suivi
	return vChosen ?: vHolder ?: vIds.firstOrNull()
}

/*
	Nom du membre de chaque ligne d'investissement, par identifiant de ligne,
	quand la famille a plusieurs profils (vide sinon) : le cashflow range
	alors les investissements par membre.
	inBudget   : budget
	inAccounts : comptes
	inProfiles : profils, dans l'ordre
*/
fun investmentMembers(
	inBudget   : Budget,
	inAccounts : List<Account>,
	inProfiles : List<Profile>
): Map<String, String> =
	if (inProfiles.size < 2) emptyMap()
	else inBudget.lines.filter { it.section == BudgetSection.INVESTMENT }.associate { inLine ->
		inLine.id to (investmentMember(inLine, inAccounts, inProfiles)?.let { inId -> inProfiles.first { it.id == inId }.name }.orEmpty())
	}

/*
	Construit le diagramme de cashflow : prévu (inActual faux) ou réel du
	mois (lignes et thèmes suivis seulement). Lignes nulles ignorées. Les
	investissements forment le premier thème (« Investissements ») ; les
	dépenses sont regroupées par thème (prévu : détail des lignes ; réel :
	thème seul, son réel ne se répartit pas entre ses lignes) ; le reste
	ferme la marche. Avec des membres (famille à plusieurs profils), les
	investissements forment un thème par membre (« Investissements · Alex »).
	inView    : budget comparé
	inActual  : vrai pour le réel du mois
	inMembers : nom du membre de chaque ligne d'investissement (voir investmentMembers)
*/
fun cashFlow(
	inView    : BudgetView,
	inActual  : Boolean,
	inMembers : Map<String, String> = emptyMap()
): CashFlowDiagram
{
	val vAmount = { inLine: BudgetLineView -> if (inActual) (inLine.actual ?: 0L) else inLine.line.amount }	// montant retenu
	val vLines  = { inSection: BudgetSection -> inView.section(inSection).filter { vAmount(it) > 0 } }	// lignes non nulles d'une rubrique
	val vFlow   = { inLine: BudgetLineView -> CashFlow(inLine.line.name.ifBlank { inLine.line.section.label }, vAmount(inLine), inLine.line.section) }	// flux d'une ligne
	val vGroups = { inSection: BudgetSection, inDefault: ((BudgetLineView) -> String)? ->
		vLines(inSection)
			.groupBy { inLine -> inDefault?.invoke(inLine) ?: inLine.theme?.label ?: "\u0000${inLine.line.id}" }
			.map { (inKey, inMembers) ->
				val vItems = inMembers.map(vFlow).sortedByDescending { it.amount }			// lignes du thème
				val vName  = if (inKey.startsWith("\u0000")) vItems.single().name else inKey	// nom du thème
				CashGroup(vName, inSection, if (vItems.size == 1 && vItems.single().name == vName) emptyList() else vItems, vItems.sumOf { it.amount })
			}
			.sortedByDescending { it.amount }
	}																					// thèmes d'une rubrique
	val vIn      = vLines(BudgetSection.INCOME).map(vFlow).sortedByDescending { it.amount }	// entrées
	val vSpend   = if (inActual) inView.themes.filter { it.actual > 0 }.map { CashGroup(it.theme.label, BudgetSection.EXPENSE, emptyList(), it.actual) }.sortedByDescending { it.amount }
		else vGroups(BudgetSection.EXPENSE, null)										// dépenses par thème
	val vInvest  = { inLine: BudgetLineView -> inMembers[inLine.line.id]?.takeIf { it.isNotEmpty() }?.let { "${BudgetSection.INVESTMENT.label} · $it" } ?: BudgetSection.INVESTMENT.label }	// thème d'un investissement : par membre
	val vOut     = vGroups(BudgetSection.INVESTMENT, vInvest) + vSpend					// sorties par thème
	val vInSum   = vIn.sumOf { it.amount }												// total des entrées
	val vOutSum  = vOut.sumOf { it.amount }												// total des sorties
	return CashFlowDiagram(
		sources = if (vOutSum > vInSum) vIn + CashFlow("Déficit", vOutSum - vInSum, null) else vIn,
		groups  = if (vInSum > vOutSum) vOut + CashGroup("Reste", null, emptyList(), vInSum - vOutSum) else vOut,
		total   = maxOf(vInSum, vOutSum),
		deficit = vOutSum > vInSum
	)
}
