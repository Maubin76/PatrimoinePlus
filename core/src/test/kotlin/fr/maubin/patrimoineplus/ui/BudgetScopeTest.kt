package fr.maubin.patrimoineplus.ui

import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.data.backup.BackupRead
import fr.maubin.patrimoineplus.data.backup.readBackupXlsx
import fr.maubin.patrimoineplus.data.backup.writeBackupXlsx
import fr.maubin.patrimoineplus.data.budgetOf
import fr.maubin.patrimoineplus.data.demoBackupFile
import fr.maubin.patrimoineplus.data.familyMonthPlans
import fr.maubin.patrimoineplus.data.sync.mergeBackups
import fr.maubin.patrimoineplus.data.withBudget
import fr.maubin.patrimoineplus.data.withCurrentMonthPlan
import fr.maubin.patrimoineplus.domain.d
import fr.maubin.patrimoineplus.domain.eur
import fr.maubin.patrimoineplus.domain.kChecking
import fr.maubin.patrimoineplus.domain.kGroceries
import fr.maubin.patrimoineplus.domain.kLivret
import fr.maubin.patrimoineplus.domain.opening
import fr.maubin.patrimoineplus.domain.standard
import fr.maubin.patrimoineplus.domain.transfer
import fr.maubin.patrimoineplus.domain.model.Account
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.domain.model.Ownership
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.budgetScope
import fr.maubin.patrimoineplus.ui.budget.compareBudget
import fr.maubin.patrimoineplus.ui.budget.themeDetails
import fr.maubin.patrimoineplus.ui.budget.themeSpending
import fr.maubin.patrimoineplus.ui.goals.MonthGoalKind
import fr.maubin.patrimoineplus.ui.goals.currentMonthPlan
import fr.maubin.patrimoineplus.ui.goals.evaluateMonth
import fr.maubin.patrimoineplus.ui.goals.monthPlans
import fr.maubin.patrimoineplus.ui.goals.monthSaved
import fr.maubin.patrimoineplus.ui.goals.planMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.YearMonth

/*
	Budget global : domaines des catégories (choisis ou tirés du nom), comptes
	suivis (comptes courants joints par défaut, choix, comptés en entier),
	détail des dépenses par catégorie, objectifs du mois tirés tout seuls du
	budget et figés à la fin du mois ; domaines et comptes suivis rangés dans
	le classeur et fusionnés à la synchronisation (format 10).
*/
class BudgetScopeTest
{
	private val kToday   = d("2026-10-12")													// date du jour
	private val kJoint   = Account("joint", "Compte joint", AccountType.CHECKING, owners = listOf(Ownership("moi", 50), Ownership("alex", 50)))	// compte courant joint
	private val kMine    = Account("perso", "Compte perso", AccountType.CHECKING, owners = listOf(Ownership("moi", 100)))	// compte courant personnel
	private val kOuting  = Category("sorties", "Restaurants", "fork", CategoryKind.EXPENSE)	// tirée du nom : Vie quotidienne
	private val kData    = DataSet(
		listOf(kJoint, kMine, kLivret), listOf(kGroceries, kOuting), emptyList(),
		listOf(
			opening("2026-09-01", kJoint, eur(4_000.0)),
			opening("2026-09-01", kMine, eur(2_000.0)),
			standard("2026-10-03", kJoint, -eur(300.0), kGroceries),					// courses sur le compte joint
			standard("2026-10-05", kJoint, -eur(80.0), kOuting),						// restaurant sur le compte joint
			standard("2026-10-06", kMine, -eur(500.0), kGroceries),						// courses personnelles : hors budget
			transfer("2026-10-08", kJoint, kLivret, eur(200.0)),						// épargne depuis le compte joint
			transfer("2026-10-09", kMine, kLivret, eur(100.0))							// épargne personnelle : hors budget
		),
		emptyList(), emptyList()
	)																					// opérations
	private val kBudget  = Budget(listOf(
		BudgetLine("1", BudgetSection.EXPENSE, "Courses", eur(400.0), theme = ExpenseTheme.LIVING),
		BudgetLine("2", BudgetSection.EXPENSE, "Sorties", eur(100.0), theme = ExpenseTheme.PLEASURE),
		BudgetLine("3", BudgetSection.INVESTMENT, "Livret A", eur(150.0), accountId = kLivret.id)
	))																					// budget prévisionnel

	/*
		Comptes suivis : par défaut les comptes courants joints ; sans compte
		joint, tous les comptes ; un choix (comptes encore existants) l'emporte.
	*/
	@Test
	fun scope()
	{
		assertEquals(setOf(kJoint.id) to false, budgetScope(kBudget, kData.accounts).let { it.accounts to it.chosen })
		assertNull(budgetScope(kBudget, listOf(kChecking, kLivret)).accounts)
		assertEquals(setOf(kMine.id) to true, budgetScope(kBudget.copy(accounts = listOf(kMine.id, "supprime")), kData.accounts).let { it.accounts to it.chosen })
		assertNull(budgetScope(kBudget.copy(accounts = listOf("supprime")), listOf(kChecking)).accounts)
	}

	/*
		Groupes : tirés du nom par défaut (Restaurants → Plaisirs) ; choisis,
		ils rangent la catégorie ailleurs (Restaurants → Imprévus / Divers) ;
		seules les dépenses des comptes suivis comptent, en entier ; détail
		par catégorie, du plus fort au plus faible.
	*/
	@Test
	fun domainsAndDetails()
	{
		val vMonth  = YearMonth.of(2026, 10)													// mois
		assertEquals(mapOf(ExpenseTheme.LIVING to eur(300.0), ExpenseTheme.PLEASURE to eur(80.0)), themeSpending(kData, vMonth, kBudget).filterValues { it != 0L })
		val vChosen = kBudget.copy(domains = mapOf(kOuting.id to ExpenseTheme.MISC))			// Restaurants → Imprévus / Divers
		assertEquals(ExpenseTheme.MISC, vChosen.themeOf(kOuting.id, kOuting.name))
		assertEquals(mapOf(ExpenseTheme.LIVING to eur(300.0), ExpenseTheme.MISC to eur(80.0)), themeSpending(kData, vMonth, vChosen).filterValues { it != 0L })
		val vAll    = kBudget.copy(accounts = listOf(kJoint.id, kMine.id))						// deux comptes suivis
		assertEquals(listOf("Alimentation" to eur(800.0)), themeDetails(kData, vMonth, vAll).getValue(ExpenseTheme.LIVING).filter { it.categoryId != null }.map { it.name to it.amount })
		assertEquals(eur(380.0), compareBudget(kBudget, kData, vMonth).actualTotal(BudgetSection.EXPENSE))
	}

	/*
		Objectifs du mois : tirés du budget (premier jour du mois comme date),
		évalués sur les comptes suivis, avec le détail des dépenses ; épargne
		mise de côté depuis les comptes courants suivis seulement.
	*/
	@Test
	fun monthGoals()
	{
		val vBudget = kBudget.copy(domains = mapOf(kOuting.id to ExpenseTheme.PLEASURE))		// Restaurants → Plaisirs
		val vPlan   = currentMonthPlan(vBudget, kData, kToday)!!								// objectifs d'octobre
		assertEquals("2026-10-01", vPlan.confirmed)
		val vViews  = evaluateMonth(vPlan, kData, vBudget, kToday)								// objectifs évalués
		assertEquals(listOf(eur(300.0), eur(80.0), eur(200.0)), vViews.map { it.actual })
		assertEquals(listOf("Alimentation", "Courses"), vViews.first().details.map { it.name })	// la ligne libre « Courses » reste à rattacher (prévu seulement)
		assertTrue(vViews.single { it.goal.kind == MonthGoalKind.SAVING }.details.isEmpty())
		assertEquals(eur(300.0), monthSaved(kData, YearMonth.of(2026, 10)))
		assertNull(currentMonthPlan(Budget(), kData, kToday))
		val vPast   = planMonth(vBudget, kData, YearMonth.of(2026, 9))							// septembre, figé
		assertEquals(listOf("2026-09", "2026-10"), monthPlans(listOf(vPast, vPlan.copy(goals = emptyList())), vBudget, kData, kToday).map { it.month })
		assertEquals(vPlan, monthPlans(listOf(vPast), vBudget, kData, kToday).last())
	}

	/*
		Fichier d'échange : les objectifs du mois en cours suivent le budget
		(une seule écriture, puis rien tant que le budget ne change pas), les
		mois passés restent figés, un budget vide les retire ; domaines et
		comptes suivis relus du classeur et réunis à la fusion.
	*/
	@Test
	fun exchangeFile()
	{
		val vDemo   = demoBackupFile()																// démonstration
		val vToday  = d("2026-10-08")																// date de la démonstration
		val vData   = vDemo.withBudget(kBudget.copy(lines = kBudget.lines.dropLast(1)))			// budget sans investissement
		val vFirst  = vData.withCurrentMonthPlan(vToday)!!											// objectifs d'octobre gardés
		assertEquals(listOf("2026-10"), vFirst.familyMonthPlans().map { it.month })
		assertNull(vFirst.withCurrentMonthPlan(vToday))
		assertNull(vFirst.withCurrentMonthPlan(d("2026-10-30")))
		val vNext   = vFirst.withCurrentMonthPlan(d("2026-11-02"))!!								// novembre : octobre reste figé
		assertEquals(listOf("2026-10", "2026-11"), vNext.familyMonthPlans().map { it.month })
		assertEquals(vFirst.familyMonthPlans().single(), vNext.familyMonthPlans().first())
		assertFalse(vNext.withBudget(Budget()).withCurrentMonthPlan(d("2026-11-02"))!!.familyMonthPlans().any { it.month == "2026-11" })
		val vCat    = vDemo.categories.first { it.kind == CategoryKind.EXPENSE.name }				// catégorie de dépense
		val vAcc    = vDemo.accounts.first { it.type == AccountType.CHECKING.name }				// compte courant
		val vSet    = vDemo.withBudget(Budget(domains = mapOf(vCat.id to ExpenseTheme.PLEASURE), accounts = listOf(vAcc.id)))	// réglages du budget
		val vOut    = ByteArrayOutputStream().also { writeBackupXlsx(vSet, it) }					// classeur écrit
		val vRead   = readBackupXlsx(ByteArrayInputStream(vOut.toByteArray()))					// classeur relu
		assertTrue(vRead is BackupRead.Valid)
		assertEquals(vSet.budgetOf(), (vRead as BackupRead.Valid).file.budgetOf())
		val vOther  = vDemo.withBudget(Budget(domains = mapOf(vDemo.categories.last { it.kind == CategoryKind.EXPENSE.name }.id to ExpenseTheme.FIXED)))	// autre appareil
		val vMerged = mergeBackups(vDemo, vSet, vOther)												// fusion
		assertTrue(vMerged.conflicts.isEmpty())
		assertEquals(2, vMerged.file.budgetOf().domains.size)
		assertEquals(listOf(vAcc.id), vMerged.file.budgetOf().accounts)
		assertNotNull(vMerged.file.budgetAccounts.singleOrNull())
	}
}
