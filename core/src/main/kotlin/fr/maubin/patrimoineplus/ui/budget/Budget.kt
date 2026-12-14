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
import fr.maubin.patrimoineplus.domain.model.Category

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
	Groupe d'une dépense, le même dans le budget, les objectifs du mois et
	le cashflow : chaque catégorie de dépense appartient à un groupe (choisi,
	sinon tiré de son nom, voir themeOfCategory). Les investissements forment
	à côté un sixième groupe, la rubrique Investissements du budget.
	label : nom affiché
*/
enum class ExpenseTheme(val label: String)
{
	FIXED("Charges fixes"),															// même montant chaque mois : logement, assurances, abonnements, impôts, crédits
	LIVING("Vie courante"),															// variable mais indispensable : alimentation, transports, santé
	PLEASURE("Plaisirs"),															// variable et choisi : restaurants, sorties, loisirs, shopping
	PROJECTS("Projets et occasions"),												// irrégulier, à provisionner : vacances, cadeaux
	MISC("Imprévus / Divers")														// le reste, à garder petit
}

// Anciens thèmes du budget (avant les groupes), relus dans leur groupe.
private val kLegacyThemes = mapOf(
	"DAILY" to ExpenseTheme.LIVING, "Vie quotidienne" to ExpenseTheme.LIVING,
	"SUBSCRIPTIONS" to ExpenseTheme.FIXED, "Abonnements" to ExpenseTheme.FIXED,
	"TRANSPORT" to ExpenseTheme.LIVING, "Transports" to ExpenseTheme.LIVING,
	"HOUSING" to ExpenseTheme.FIXED, "Logement" to ExpenseTheme.FIXED,
	"CREDIT" to ExpenseTheme.FIXED, "Crédit" to ExpenseTheme.FIXED
)

/*
	Groupe lu d'un fichier : nom ou libellé d'un groupe, ou d'un ancien thème
	(Vie quotidienne et Transports → Vie courante ; Logement, Abonnements et
	Crédit → Charges fixes). Lève IllegalArgumentException s'il est inconnu.
	inStored : valeur lue
*/
fun expenseThemeOf(inStored: String): ExpenseTheme =
	ExpenseTheme.entries.firstOrNull { it.name == inStored || it.label.equals(inStored, ignoreCase = true) }
		?: kLegacyThemes[inStored]
		?: kLegacyThemes.entries.firstOrNull { it.key.equals(inStored, ignoreCase = true) }?.value
		?: throw IllegalArgumentException("Groupe de dépenses inconnu : « $inStored ».")

/*
	Mots du nom d'une catégorie qui la rangent dans un groupe (début de mot,
	sans accents ni majuscules).
*/
private val kGroupWords = listOf(
	ExpenseTheme.FIXED    to listOf("logement", "loyer", "charge", "electricite", "energie", "gaz", "internet", "box", "assurance", "mutuelle", "abonnement", "telephon", "mobile", "streaming", "impot", "taxe", "credit", "pret", "emprunt", "mensualite"),
	ExpenseTheme.LIVING   to listOf("alimentation", "course", "supermarche", "cantine", "repas", "transport", "essence", "carburant", "peage", "navigo", "train", "parking", "sante", "pharmacie", "medecin", "consultation", "mutuel", "enfant", "ecole", "creche", "scolar"),
	ExpenseTheme.PLEASURE to listOf("restaurant", "resto", "sortie", "loisir", "activite", "plaisir", "shopping", "vetement", "habillement", "bar", "cinema", "culture", "jeu", "sport"),
	ExpenseTheme.PROJECTS to listOf("vacance", "voyage", "cadeau", "noel", "anniversaire", "projet", "fete", "mariage"),
	ExpenseTheme.MISC     to listOf("divers", "imprevu", "autre", "retrait", "espece")
)

/*
	Groupe d'une catégorie de dépense d'après son nom (sans accents ni
	majuscules, singulier ou pluriel) : Charges fixes (logement, assurances,
	abonnements, impôts, crédits…), Vie courante (alimentation, transports,
	santé…), Plaisirs (restaurants, sorties, loisirs, shopping…), Projets et
	occasions (vacances, cadeaux…) ; tout autre nom va dans Imprévus / Divers.
	« Prêt-à-porter » est du shopping, pas un crédit.
	inName : nom de la catégorie
*/
fun themeOfCategory(inName: String): ExpenseTheme
{
	val vKey   = plainName(inName)																// nom sans accents
	val vWords = vKey.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }					// mots
	if (Regex("^pret[^a-z]+a[^a-z]+porter").containsMatchIn(vKey)) return ExpenseTheme.PLEASURE
	return kGroupWords.firstOrNull { (_, inWords) -> vWords.any { inWord -> inWords.any { inWord.startsWith(it) } } }?.first ?: ExpenseTheme.MISC
}

/*
	Vrai pour une catégorie d'intérêts d'emprunt (« Crédit », « Prêt »,
	« Emprunt », pas « Prêt-à-porter ») : catégorie proposée pour les intérêts
	d'un crédit.
	inName : nom de la catégorie
*/
fun isLoanCategory(inName: String): Boolean
{
	val vKey   = plainName(inName)																// nom sans accents
	val vFirst = vKey.split(Regex("[^a-z]+")).firstOrNull { it.isNotEmpty() }.orEmpty()	// premier mot
	return vFirst in setOf("credit", "credits", "pret", "prets", "emprunt", "emprunts") && !Regex("^pret[^a-z]+a[^a-z]+porter").containsMatchIn(vKey)
}

/*
	Nom sans accents ni majuscules, espaces autour retirés.
	inName : nom
*/
fun plainName(inName: String): String =
	java.text.Normalizer.normalize(inName.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

/*
	Vrai si deux noms désignent la même chose : sans accents ni majuscules,
	au singulier ou au pluriel (« Cadeau » et « cadeaux »).
	inA : premier nom
	inB : second nom
*/
fun sameName(
	inA : String,
	inB : String
): Boolean
{
	val vSingular = { inName: String -> plainName(inName).replace(Regex("[sx]$"), "") }	// au singulier
	return vSingular(inA) == vSingular(inB)
}

/*
	Catégorie de dépense conseillée.
	name : nom
	icon : clé d'icône
*/
data class SuggestedCategory(
	val name : String,
	val icon : String
)

// Catégories de dépense conseillées pour les cinq groupes, dans l'ordre des groupes.
val kSuggestedCategories = listOf(
	SuggestedCategory("Logement", "home"), SuggestedCategory("Assurances", "shield"), SuggestedCategory("Abonnements", "repeat"), SuggestedCategory("Impôts", "bank"),
	SuggestedCategory("Alimentation", "cart"), SuggestedCategory("Transport", "car"), SuggestedCategory("Santé", "health"),
	SuggestedCategory("Restaurants", "food"), SuggestedCategory("Loisirs", "ticket"), SuggestedCategory("Shopping", "bag"),
	SuggestedCategory("Vacances", "plane"), SuggestedCategory("Cadeaux", "gift"),
	SuggestedCategory("Divers", "dots")
)

/*
	Catégories conseillées qui manquent parmi les noms donnés.
	inNames : noms des catégories de dépense existantes
*/
fun missingSuggestions(inNames: List<String>): List<SuggestedCategory> =
	kSuggestedCategories.filter { inSuggested -> inNames.none { sameName(it, inSuggested.name) } }

// Catégorie du montant prévu pour le capital des crédits (ligne de dépense sans vraie catégorie).
const val kCapitalCategory = "*capital"

/*
	Ligne du budget prévisionnel mensuel.
	id         : identifiant
	section    : rubrique
	name       : nom libre
	amount     : montant mensuel prévu, en centimes (positif)
	categoryId : entrée : catégorie suivie pour comparer au réel ; dépense : sa
	             catégorie (une ligne par catégorie, montant prévu ; kCapitalCategory
	             pour le capital des crédits) ; null sinon
	accountId  : compte suivi (investissements : versements reçus) ; null sinon
	theme      : groupe d'une ancienne dépense libre, pas encore rattachée à une
	             catégorie (« à rattacher ») ; null sinon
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
		Groupe d'une ligne de dépense : celui de sa catégorie (Charges fixes
		pour le capital des crédits), sinon celui d'une ancienne ligne libre
		(Imprévus / Divers par défaut).
		inLine  : ligne de dépense
		inNames : noms des catégories, par identifiant
	*/
	fun themeOfLine(
		inLine  : BudgetLine,
		inNames : Map<String, String>
	): ExpenseTheme =
		when (val vId = inLine.categoryId)
		{
			kCapitalCategory -> ExpenseTheme.FIXED
			null             -> inLine.theme ?: ExpenseTheme.MISC
			else             -> inNames[vId]?.let { themeOf(vId, it) } ?: inLine.theme ?: ExpenseTheme.MISC
		}

	/*
		Montant prévu pour une catégorie de dépense (0 sans ligne).
		inCategoryId : catégorie, ou kCapitalCategory
	*/
	fun plannedFor(inCategoryId: String): Long = lines.filter { it.section == BudgetSection.EXPENSE && it.categoryId == inCategoryId }.sumOf { it.amount }

	/*
		Budget dont le montant prévu d'une catégorie de dépense est remplacé
		(ligne d'identifiant stable « cat:<catégorie> », retirée à 0).
		inCategoryId : catégorie, ou kCapitalCategory
		inName       : nom de la catégorie
		inAmount     : montant mensuel prévu, en centimes
	*/
	fun withPlanned(
		inCategoryId : String,
		inName       : String,
		inAmount     : Long
	): Budget
	{
		val vKept = lines.filterNot { it.section == BudgetSection.EXPENSE && it.categoryId == inCategoryId }	// autres lignes
		return copy(lines = if (inAmount <= 0L) vKept else vKept + BudgetLine("cat:$inCategoryId", BudgetSection.EXPENSE, inName, inAmount, categoryId = inCategoryId))
	}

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
	Budget dont les anciennes dépenses libres portant le nom d'une catégorie
	de dépense (sans accents ni majuscules, singulier ou pluriel) deviennent le
	montant prévu de cette catégorie, et dont les lignes d'une même catégorie
	sont réunies en une seule (identifiant stable « cat:<catégorie> » : deux
	appareils qui reprennent le même budget écrivent la même chose). Les autres
	lignes libres restent « à rattacher ».
	inCategories : catégories
*/
fun Budget.normalized(inCategories: List<Category>): Budget
{
	val vExpenses = inCategories.filter { it.kind == CategoryKind.EXPENSE }					// catégories de dépense
	val vLines    = lines.map { inLine ->
		if (inLine.section != BudgetSection.EXPENSE || inLine.categoryId != null) inLine
		else vExpenses.filter { !it.archived }.ifEmpty { vExpenses }.firstOrNull { sameName(it.name, inLine.name) }?.let { inLine.copy(categoryId = it.id, theme = null) } ?: inLine
	}																						// lignes rattachées par leur nom
	val vNames    = vExpenses.associate { it.id to it.name }								// noms des catégories
	val vMerged   = vLines.filter { it.section == BudgetSection.EXPENSE && it.categoryId != null }.groupBy { it.categoryId!! }.map { (inId, inGroup) ->
		BudgetLine("cat:$inId", BudgetSection.EXPENSE, if (inId == kCapitalCategory) kRepaidCapital else vNames[inId] ?: inGroup.first().name, inGroup.sumOf { it.amount }, categoryId = inId)
	}																						// une ligne par catégorie
	val vResult   = vLines.filterNot { it.section == BudgetSection.EXPENSE && it.categoryId != null } + vMerged	// budget repris
	return if (vResult.toSet() == lines.toSet() && vResult.size == lines.size) this else copy(lines = vResult)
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
fun decodeBudget(inText: String): Budget =
	runCatching { kJson.decodeFromString(Budget.serializer(), kLegacyThemes.entries.filter { it.key.all { inChar -> inChar.isUpperCase() } }.fold(inText) { inAcc, (inOld, inNew) -> inAcc.replace("\"$inOld\"", "\"${inNew.name}\"") }) }.getOrDefault(Budget())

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
	val vThemeOf  = { inLine: BudgetLine -> inBudget.themeOfLine(inLine, vNames) }	// groupe d'une dépense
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
		val vLines = vViews.filter { it.theme == inTheme }									// lignes du groupe
		if (vLines.isEmpty() && (vSpent[inTheme] ?: 0L) == 0L) null else ThemeView(inTheme, vLines, vSpent[inTheme] ?: 0L)
	}																				// groupes prévus ou dépensés
	return BudgetView(inMonth, vViews, inBudget, vThemes)
}

/*
	Dépense d'un mois dans une catégorie (détail d'un groupe).
	categoryId : catégorie ; null pour le capital remboursé des crédits et pour
	             une ancienne ligne libre du budget
	name       : nom affiché
	amount     : dépenses nettes du mois (remboursements déduits)
	planned    : montant prévu au budget
*/
data class CategorySpend(
	val categoryId : String?,
	val name       : String,
	val amount     : Long,
	val planned    : Long = 0
)

const val kRepaidCapital = "Capital remboursé"									// ligne du capital remboursé dans le détail du domaine Crédit

/*
	Dépenses et montants prévus d'un mois par groupe et par catégorie, sur
	les comptes suivis par le budget (dépenses nettes, remboursements
	déduits), chaque catégorie dans son groupe (choisi, sinon tiré de son
	nom) : catégories dépensées ou prévues au budget, capital remboursé des
	crédits non suivis en investissement (« Capital remboursé », Charges
	fixes), anciennes lignes libres à rattacher (prévu seulement). Du plus
	dépensé au moins dépensé, puis du plus prévu au moins prévu.
	inData   : données
	inMonth  : mois
	inBudget : budget (montants prévus, groupes, comptes suivis)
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
	val vSpent    = vMonthTxs
		.filter { it.hasCategory && it.categoryId in vExpense && vScope.covers(it) }
		.groupBy { it.categoryId!! }
		.mapValues { (_, inTxs) -> -inTxs.sumOf { vScope.categoryAmount(it) } }		// dépenses nettes par catégorie
	val vExpenseLines = inBudget.lines.filter { it.section == BudgetSection.EXPENSE }	// lignes de dépense
	val vCategoryIds  = (vSpent.filterValues { it != 0L }.keys + vExpenseLines.mapNotNull { it.categoryId }.filter { it in vExpense }).distinct()	// catégories à détailler
	val vRows     = vCategoryIds.map { inId ->
		inBudget.themeOf(inId, vExpense.getValue(inId).name) to CategorySpend(inId, vExpense.getValue(inId).name, vSpent[inId] ?: 0L, inBudget.plannedFor(inId))
	}.toMutableList()																	// catégories
	val vLoans    = inData.accounts.filter { it.type == AccountType.LOAN }.map { it.id }.toSet()	// comptes Crédit
	val vRepaid   = vMonthTxs
		.filter { (it.kind == TransactionKind.TRANSFER || it.kind == TransactionKind.LOAN_PAYMENT) && vScope.covers(it) }
		.sumOf { inTx -> inTx.postings.filter { it.accountId in vLoans && it.accountId !in vTracked && it.amountCents > 0 }.sumOf { it.amountCents } }	// capital remboursé dans le mois
	val vCapital  = inBudget.plannedFor(kCapitalCategory)								// capital prévu
	if (vRepaid != 0L || vCapital != 0L) vRows += ExpenseTheme.FIXED to CategorySpend(null, kRepaidCapital, vRepaid, vCapital)
	vExpenseLines.filter { it.categoryId == null || (it.categoryId != kCapitalCategory && it.categoryId !in vExpense) }.forEach { inLine ->
		vRows += (inLine.theme ?: ExpenseTheme.MISC) to CategorySpend(null, inLine.name.ifBlank { "Ligne sans nom" }, 0L, inLine.amount)
	}																					// anciennes lignes libres
	return vRows.groupBy({ it.first }, { it.second }).mapValues { (_, inList) -> inList.sortedWith(compareByDescending<CategorySpend> { it.amount }.thenByDescending { it.planned }) }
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
