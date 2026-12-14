package fr.maubin.patrimoineplus.ui.goals

import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.domain.calc.Ledger
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.compareBudget
import fr.maubin.patrimoineplus.ui.budget.themeDetails
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import fr.maubin.patrimoineplus.ui.budget.CategorySpend
import fr.maubin.patrimoineplus.ui.budget.budgetScope

// Objectifs du mois : tirés automatiquement du budget (mois type commun à
// toute la famille), une dépense maximale par domaine et une épargne minimale
// (investissements prévus), suivis sur les opérations des comptes suivis par
// le budget ; le mois en cours suit le budget, un mois écoulé reste figé
// (historique consultable).

/*
	Nature d'un objectif du mois.
*/
enum class MonthGoalKind
{
	SPENDING,																			// dépenses d'un thème, au plus la cible
	SAVING																				// mis de côté dans le mois, au moins la cible
}

/*
	Objectif d'un mois.
	id     : identifiant
	kind   : nature
	target : cible, en centimes (positive)
	theme  : thème des dépenses suivies ; null pour l'épargne
*/
@Serializable
data class MonthGoal(
	val id     : String,
	val kind   : MonthGoalKind,
	val target : Long,
	val theme  : ExpenseTheme? = null
)
{
	// Intitulé : nom du groupe de dépenses, ou « Investissements » (sixième groupe du budget).
	val label: String get() = theme?.label ?: "Investissements"
}

/*
	Objectifs fixés pour un mois.
	month     : mois (AAAA-MM)
	confirmed : date à laquelle ils ont été fixés (AAAA-MM-JJ)
	goals     : objectifs : dépenses par thème, puis épargne
*/
@Serializable
data class MonthPlan(
	val month     : String,
	val confirmed : String,
	val goals     : List<MonthGoal>
)
{
	// Mois des objectifs.
	val yearMonth: YearMonth get() = YearMonth.parse(month)
}

/*
	État d'un objectif du mois.
	label : libellé affiché
*/
enum class MonthGoalStatus(val label: String)
{
	IN_PROGRESS("En cours"),																// mois en cours, objectif encore tenable ou pas encore atteint
	KEPT("Tenu"),																		// dépenses restées sous la cible sur le mois écoulé
	EXCEEDED("Dépassé"),																	// dépenses au-delà de la cible
	REACHED("Atteint"),																	// épargne au moins égale à la cible
	MISSED("Manqué")																		// épargne sous la cible, mois écoulé
}

/*
	Objectif du mois évalué.
	goal    : objectif
	actual  : réel du mois (dépenses du domaine, ou mis de côté), à la date du jour pour le mois en cours
	status  : état
	details : dépenses du domaine par catégorie, de la plus forte à la plus faible ; vide pour l'épargne
*/
data class MonthGoalView(
	val goal    : MonthGoal,
	val actual  : Long,
	val status  : MonthGoalStatus,
	val details : List<CategorySpend> = emptyList()
)
{
	// Avancement : part de la cible consommée (dépenses) ou atteinte (épargne), en % (0 à 100, au-delà pour un dépassement).
	val percent: Int get() = if (goal.target <= 0) 0 else (actual.coerceAtLeast(0L) * 100 / goal.target).toInt()

	// Vrai si l'objectif est réussi (tenu ou atteint).
	val success: Boolean get() = status == MonthGoalStatus.KEPT || status == MonthGoalStatus.REACHED
}

/*
	Objectifs d'un mois tirés du budget : pour chaque thème de dépenses prévu,
	« au plus le total du thème » ; « mettre de côté au moins le total des
	investissements prévus » s'il y en a. Identifiants stables d'un appel à
	l'autre (mois et thème) ; date de fixation : le premier jour du mois, si
	bien que deux appareils qui figent le même budget écrivent la même chose.
	inBudget : budget prévisionnel
	inData   : données (thèmes des lignes d'un ancien budget)
	inMonth  : mois
	inToday  : date de la confirmation ; null : premier jour du mois
*/
fun planMonth(
	inBudget : Budget,
	inData   : DataSet,
	inMonth  : YearMonth,
	inToday  : LocalDate? = null
): MonthPlan
{
	val vView    = compareBudget(inBudget, inData, inMonth)							// budget rangé par thème
	val vSpend   = vView.themes.filter { it.planned > 0 }.map { MonthGoal("$inMonth:${it.theme.name}", MonthGoalKind.SPENDING, it.planned, it.theme) }	// dépenses par thème
	val vInvest  = inBudget.total(BudgetSection.INVESTMENT)								// investissements prévus
	val vSave    = if (vInvest > 0) listOf(MonthGoal("$inMonth:EPARGNE", MonthGoalKind.SAVING, vInvest)) else emptyList()	// épargne du mois
	return MonthPlan(inMonth.toString(), (inToday ?: inMonth.atDay(1)).toString(), vSpend + vSave)
}

/*
	Objectifs du mois en cours tirés du budget ; null si le budget ne prévoit
	ni dépense ni investissement.
	inBudget : budget
	inData   : données de toute la famille
	inToday  : date du jour
*/
fun currentMonthPlan(
	inBudget : Budget,
	inData   : DataSet,
	inToday  : LocalDate
): MonthPlan? = planMonth(inBudget, inData, YearMonth.from(inToday)).takeIf { it.goals.isNotEmpty() }

/*
	Objectifs de tous les mois : ceux figés des mois écoulés, puis ceux du
	mois en cours tirés du budget (remplacent ceux déjà gardés pour ce mois) ;
	mois du plus ancien au plus récent, mois à venir écartés.
	inStored : objectifs gardés mois par mois
	inBudget : budget
	inData   : données de toute la famille
	inToday  : date du jour
*/
fun monthPlans(
	inStored : List<MonthPlan>,
	inBudget : Budget,
	inData   : DataSet,
	inToday  : LocalDate
): List<MonthPlan>
{
	val vMonth = YearMonth.from(inToday)												// mois en cours
	val vPast  = inStored.filter { it.yearMonth.isBefore(vMonth) }.map { it.byGroup() }	// mois écoulés, figés, relus par groupe
	return (vPast + listOfNotNull(currentMonthPlan(inBudget, inData, inToday))).sortedBy { it.month }
}

/*
	Objectifs du mois relus par groupe : les objectifs de dépenses figés avec
	d'anciens thèmes qui tombent dans le même groupe (Logement et Crédit dans
	Charges fixes) n'en font plus qu'un, de cible la somme des leurs ;
	identifiant « mois:GROUPE ». Objectifs rangés dans l'ordre des groupes,
	l'épargne à la fin. Inchangé s'il n'y a rien à réunir.
*/
fun MonthPlan.byGroup(): MonthPlan
{
	val vSpend = goals.filter { it.kind == MonthGoalKind.SPENDING && it.theme != null }.groupBy { it.theme!! }	// dépenses par groupe
	if (vSpend.values.all { it.size == 1 }) return this
	val vMerged = vSpend.entries.sortedBy { it.key.ordinal }.map { (inTheme, inGoals) ->
		inGoals.singleOrNull() ?: MonthGoal("$month:${inTheme.name}", MonthGoalKind.SPENDING, inGoals.sumOf { it.target }, inTheme)
	}																					// un objectif par groupe
	return copy(goals = vMerged + goals.filterNot { it.kind == MonthGoalKind.SPENDING && it.theme != null })
}

/*
	Objectifs avec les objectifs d'un mois fixés (ceux déjà fixés pour ce mois
	sont remplacés) ; mois rangés du plus ancien au plus récent.
	inPlan : objectifs du mois
*/
fun Goals.withPlan(inPlan: MonthPlan): Goals =
	copy(months = (months.filterNot { it.month == inPlan.month } + inPlan).sortedBy { it.month })

/*
	Mis de côté dans un mois : virements nets des comptes Courant vers
	l'épargne et la bourse (comme « Mis de côté » du tableau de bord), limités
	aux comptes courants suivis par le budget.
	inData   : données
	inMonth  : mois
	inBudget : budget (comptes suivis) ; par défaut, tous les comptes courants
*/
fun monthSaved(
	inData   : DataSet,
	inMonth  : YearMonth,
	inBudget : Budget? = null
): Long
{
	val vLedger   = Ledger(inData.transactions)											// grand livre
	val vById     = inData.accounts.associateBy { it.id }								// comptes par identifiant
	val vExpenses = inData.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id }.toSet()	// catégories de dépense
	val vScope    = inBudget?.let { budgetScope(it, inData.accounts).accounts }			// comptes suivis ; null : tous
	return -inData.accounts.filter { it.type == AccountType.CHECKING && (vScope == null || it.id in vScope) }.sumOf { vLedger.monthSummary(it, inMonth, vById, vExpenses).savings }
}

/*
	Évalue les objectifs d'un mois sur les opérations des comptes suivis par
	le budget, comptées en entier : dépenses du domaine (au plus la cible, avec
	leur détail par catégorie) ou mis de côté (au moins la cible) ; le mois en
	cours est arrêté à aujourd'hui (opérations à venir exclues).
	inPlan   : objectifs du mois
	inData   : données de toute la famille
	inBudget : budget (domaines, comptes suivis, comptes suivis en investissement)
	inToday  : date du jour
*/
fun evaluateMonth(
	inPlan   : MonthPlan,
	inData   : DataSet,
	inBudget : Budget,
	inToday  : LocalDate
): List<MonthGoalView>
{
	val vMonth = inPlan.yearMonth																// mois des objectifs
	val vPast  = vMonth.isBefore(YearMonth.from(inToday))									// mois écoulé
	val vData  = inData.copy(transactions = inData.transactions.filter { !it.isUpcoming(inToday) })	// opérations passées
	val vSpent = themeDetails(vData, vMonth, inBudget)										// dépenses par domaine et catégorie
	val vSaved = monthSaved(vData, vMonth, inBudget)										// mis de côté
	return inPlan.goals.map { inGoal ->
		when (inGoal.kind)
		{
			MonthGoalKind.SPENDING ->
			{
				val vDetail = vSpent[inGoal.theme].orEmpty()									// dépenses du domaine par catégorie
				val vActual = vDetail.sumOf { it.amount }										// dépenses du domaine
				MonthGoalView(inGoal, vActual, when
				{
					vActual > inGoal.target -> MonthGoalStatus.EXCEEDED
					vPast                   -> MonthGoalStatus.KEPT
					else                    -> MonthGoalStatus.IN_PROGRESS
				}, vDetail)
			}
			MonthGoalKind.SAVING   -> MonthGoalView(inGoal, vSaved, when
			{
				vSaved >= inGoal.target -> MonthGoalStatus.REACHED
				vPast                   -> MonthGoalStatus.MISSED
				else                    -> MonthGoalStatus.IN_PROGRESS
			})
		}
	}
}
