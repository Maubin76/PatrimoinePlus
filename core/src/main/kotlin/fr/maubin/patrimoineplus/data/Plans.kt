package fr.maubin.patrimoineplus.data

import fr.maubin.patrimoineplus.data.backup.BackupFile
import fr.maubin.patrimoineplus.data.backup.BudgetLineDto
import fr.maubin.patrimoineplus.data.backup.GoalDto
import fr.maubin.patrimoineplus.data.backup.MonthGoalDto
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.goals.Goal
import fr.maubin.patrimoineplus.ui.goals.GoalKind
import fr.maubin.patrimoineplus.ui.goals.Goals
import fr.maubin.patrimoineplus.ui.goals.MonthGoal
import fr.maubin.patrimoineplus.ui.goals.MonthGoalKind
import fr.maubin.patrimoineplus.ui.goals.MonthPlan
import fr.maubin.patrimoineplus.data.backup.BudgetDomainDto
import fr.maubin.patrimoineplus.data.backup.BudgetAccountDto
import fr.maubin.patrimoineplus.domain.calc.kFamilyView
import fr.maubin.patrimoineplus.ui.goals.currentMonthPlan
import java.time.LocalDate
import java.time.YearMonth
import fr.maubin.patrimoineplus.ui.budget.expenseThemeOf

/*
	Budget de la famille rangé dans le fichier d'échange (format 8) : un seul
	budget, commun à tous les profils, avec les domaines choisis des
	catégories et les comptes suivis (format 10). Lève
	IllegalArgumentException sur une valeur inconnue (voir validateBackup).
*/
fun BackupFile.budgetOf(): Budget =
	Budget(
		lines    = budgetLines(),
		domains  = budgetDomains.associate { it.categoryId to expenseThemeOf(it.theme) },
		accounts = budgetAccounts.map { it.accountId }
	)

/*
	Lignes du budget de la famille. Lève IllegalArgumentException sur une
	valeur inconnue.
*/
private fun BackupFile.budgetLines(): List<BudgetLine> =
	budget.map { inLine ->
		BudgetLine(
			id         = inLine.id,
			section    = BudgetSection.valueOf(inLine.section),
			name       = inLine.name,
			amount     = inLine.amount,
			categoryId = inLine.categoryId,
			accountId  = inLine.accountId,
			theme      = inLine.theme?.let { expenseThemeOf(it) },
			profileId  = inLine.profileId
		)
	}

/*
	Objectifs de chaque vue rangés dans le fichier d'échange (format 8), par
	vue : identifiant du profil, ou kFamilyView pour la famille. Lève
	IllegalArgumentException sur une valeur inconnue.
*/
fun BackupFile.goalsByScope(): Map<String, Goals>
{
	val vScopes = (goals.map { it.scope } + monthGoals.map { it.scope }).distinct()	// vues qui ont des objectifs
	return vScopes.associateWith { inScope ->
		Goals(
			goals  = goals.filter { it.scope == inScope }.map { inGoal ->
				Goal(
					id          = inGoal.id,
					kind        = GoalKind.valueOf(inGoal.kind),
					title       = inGoal.title,
					target      = inGoal.target,
					accountId   = inGoal.accountId,
					accountType = inGoal.accountType?.let { AccountType.valueOf(it) },
					current     = inGoal.current,
					deadline    = inGoal.deadline,
					done        = inGoal.done,
					note        = inGoal.note
				)
			},
			months = monthGoals.filter { it.scope == inScope }.groupBy { it.month }.map { (inMonth, inRows) ->
				MonthPlan(
					month     = inMonth,
					confirmed = inRows.first().confirmed,
					goals     = inRows.filter { it.kind != null }.map { inRow ->
						MonthGoal(inRow.id.orEmpty(), MonthGoalKind.valueOf(inRow.kind!!), inRow.target, inRow.theme?.let { expenseThemeOf(it) })
					}
				)
			}.sortedBy { it.month }
		)
	}
}

/*
	Fichier dont le budget de la famille est remplacé.
	inBudget : budget
*/
fun BackupFile.withBudget(inBudget: Budget): BackupFile =
	copy(
		budget         = inBudget.lines.map { BudgetLineDto(it.id, it.section.name, it.name, it.amount, it.categoryId, it.accountId, it.theme?.name, it.profileId) },
		budgetDomains  = inBudget.domains.entries.sortedBy { it.key }.map { BudgetDomainDto(it.key, it.value.name) },
		budgetAccounts = inBudget.accounts.map { BudgetAccountDto(it) }
	)

/*
	Objectifs du mois gardés pour toute la famille (vue kFamilyView), mois du
	plus ancien au plus récent. Lève IllegalArgumentException sur une valeur
	inconnue.
*/
fun BackupFile.familyMonthPlans(): List<MonthPlan> = goalsByScope()[kFamilyView]?.months.orEmpty()

/*
	Fichier dont les objectifs du mois en cours suivent le budget : ils sont
	tirés du budget (sur les données de toute la famille) et gardés avec ceux
	de la famille, si bien qu'à la fin du mois ils restent figés dans
	l'historique ; retirés si le budget ne prévoit plus rien. Null si rien ne
	change (contenu identique d'un appareil à l'autre pour un même budget).
	inToday : date du jour
*/
fun BackupFile.withCurrentMonthPlan(inToday: LocalDate): BackupFile?
{
	val vMonth   = YearMonth.from(inToday).toString()									// mois en cours
	val vData    = runCatching { toDataSet() }.getOrNull() ?: return null				// données de toute la famille
	val vPlan    = currentMonthPlan(vData.budget, vData, inToday)						// objectifs tirés du budget
	val vStored  = monthGoals.filter { it.scope == kFamilyView && it.month == vMonth }	// lignes gardées pour ce mois
	val vRows    = vPlan?.goals?.map { MonthGoalDto(kFamilyView, vPlan.month, vPlan.confirmed, it.id, it.kind.name, it.target, it.theme?.name) }.orEmpty()	// lignes attendues
	if (vRows == vStored) return null
	return copy(monthGoals = monthGoals.filterNot { it.scope == kFamilyView && it.month == vMonth } + vRows)
}

/*
	Fichier dont les objectifs d'une vue sont remplacés ; ceux des autres vues
	sont gardés.
	inScope : vue (identifiant du profil, ou kFamilyView)
	inGoals : objectifs de la vue
*/
fun BackupFile.withGoals(
	inScope : String,
	inGoals : Goals
): BackupFile =
	copy(
		goals      = goals.filter { it.scope != inScope } + inGoals.goals.map {
			GoalDto(inScope, it.id, it.kind.name, it.title, it.target, it.accountId, it.accountType?.name, it.current, it.deadline, it.done, it.note)
		},
		monthGoals = monthGoals.filter { it.scope != inScope } + inGoals.months.flatMap { inPlan ->
			if (inPlan.goals.isEmpty()) listOf(MonthGoalDto(inScope, inPlan.month, inPlan.confirmed))	// mois fixé sans objectif
			else inPlan.goals.map { MonthGoalDto(inScope, inPlan.month, inPlan.confirmed, it.id, it.kind.name, it.target, it.theme?.name) }
		}
	)
