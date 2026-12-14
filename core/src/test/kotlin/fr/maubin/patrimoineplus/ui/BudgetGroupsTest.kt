package fr.maubin.patrimoineplus.ui

import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.domain.d
import fr.maubin.patrimoineplus.domain.eur
import fr.maubin.patrimoineplus.domain.kChecking
import fr.maubin.patrimoineplus.domain.opening
import fr.maubin.patrimoineplus.domain.standard
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.decodeBudget
import fr.maubin.patrimoineplus.ui.budget.expenseThemeOf
import fr.maubin.patrimoineplus.ui.budget.isLoanCategory
import fr.maubin.patrimoineplus.ui.budget.kCapitalCategory
import fr.maubin.patrimoineplus.ui.budget.missingSuggestions
import fr.maubin.patrimoineplus.ui.budget.normalized
import fr.maubin.patrimoineplus.ui.budget.sameName
import fr.maubin.patrimoineplus.ui.budget.themeDetails
import fr.maubin.patrimoineplus.ui.goals.currentMonthPlan
import fr.maubin.patrimoineplus.ui.goals.MonthGoal
import fr.maubin.patrimoineplus.ui.goals.MonthGoalKind
import fr.maubin.patrimoineplus.ui.goals.MonthPlan
import fr.maubin.patrimoineplus.ui.goals.byGroup
import fr.maubin.patrimoineplus.ui.goals.evaluateMonth
import fr.maubin.patrimoineplus.ui.goals.monthPlans
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/*
	Groupes du budget, les mêmes pour le budget et les objectifs : une ligne
	de dépense par catégorie ; anciennes lignes libres reprises par leur nom
	(singulier ou pluriel), les autres « à rattacher » ; détail prévu et réel
	par catégorie, capital des crédits dans les charges fixes ; catégories
	conseillées ; anciens thèmes relus dans leur groupe.
*/
class BudgetGroupsTest
{
	private val kGifts    = Category("cadeaux", "Cadeaux", "gift", CategoryKind.EXPENSE)			// projets et occasions
	private val kFood     = Category("alim", "Alimentation", "cart", CategoryKind.EXPENSE)		// vie courante
	private val kResto    = Category("resto", "Restaurants", "food", CategoryKind.EXPENSE)		// plaisirs
	private val kCats     = listOf(kGifts, kFood, kResto)											// catégories
	private val kToday    = d("2026-12-20")															// date du jour

	/*
		Le cas signalé : « Cadeaux » rangé en Plaisirs dans l'ancien budget,
		catégorie Cadeaux en Vie quotidienne dans le suivi. Désormais la ligne
		devient le montant prévu de la catégorie Cadeaux, et prévu comme réel
		tombent dans Projets et occasions ; l'objectif n'affiche plus de faux
		dépassement en Vie courante.
	*/
	@Test
	fun sameGroupForBudgetAndGoals()
	{
		val vOld    = Budget(listOf(
			BudgetLine("1", BudgetSection.EXPENSE, "cadeau", eur(50.0), theme = ExpenseTheme.PLEASURE),
			BudgetLine("2", BudgetSection.EXPENSE, "Courses", eur(400.0), theme = ExpenseTheme.LIVING)
		))																						// ancien budget à lignes libres
		val vBudget = vOld.normalized(kCats)														// repris
		assertEquals(eur(50.0), vBudget.plannedFor(kGifts.id))
		assertEquals("cat:${kGifts.id}", vBudget.lines.single { it.categoryId == kGifts.id }.id)
		assertTrue(vBudget.lines.any { it.name == "Courses" && it.categoryId == null })		// rien de ce nom : à rattacher
		assertEquals(vBudget, vBudget.normalized(kCats))
		val vData   = DataSet(listOf(kChecking), kCats, emptyList(), listOf(
			opening("2026-11-01", kChecking, eur(3_000.0)),
			standard("2026-12-05", kChecking, -eur(614.0), kGifts),
			standard("2026-12-06", kChecking, -eur(350.0), kFood)
		), emptyList(), emptyList())																// décembre : cadeaux de Noël
		val vPlan   = currentMonthPlan(vBudget, vData, kToday)!!									// objectifs de décembre
		assertEquals(listOf(ExpenseTheme.LIVING, ExpenseTheme.PROJECTS), vPlan.goals.map { it.theme })
		val vViews  = evaluateMonth(vPlan, vData, vBudget, kToday)									// suivi
		assertEquals(eur(350.0), vViews.single { it.goal.theme == ExpenseTheme.LIVING }.actual)	// les cadeaux ne gonflent plus la vie courante
		assertEquals(listOf("Cadeaux" to (eur(614.0) to eur(50.0))), vViews.single { it.goal.theme == ExpenseTheme.PROJECTS }.details.map { it.name to (it.amount to it.planned) })
	}

	/*
		Lignes par catégorie : montant prévu remplacé, retiré à 0 ; capital des
		crédits prévu dans les charges fixes, avec son réel ; ligne libre
		inconnue gardée à rattacher.
	*/
	@Test
	fun plannedPerCategory()
	{
		val vBudget = Budget().withPlanned(kFood.id, kFood.name, eur(300.0)).withPlanned(kFood.id, kFood.name, eur(320.0)).withPlanned(kCapitalCategory, "Capital remboursé", eur(400.0))	// montants prévus
		assertEquals(eur(320.0), vBudget.plannedFor(kFood.id))
		assertEquals(2, vBudget.lines.size)
		assertEquals(ExpenseTheme.FIXED, vBudget.themeOfLine(vBudget.lines.single { it.categoryId == kCapitalCategory }, emptyMap()))
		assertTrue(vBudget.withPlanned(kFood.id, kFood.name, 0).lines.none { it.categoryId == kFood.id })
		val vDetails = themeDetails(DataSet(listOf(kChecking), kCats, emptyList(), emptyList(), emptyList(), emptyList()), YearMonth.of(2026, 12), vBudget)	// rien de dépensé
		assertEquals(listOf("Capital remboursé" to eur(400.0)), vDetails.getValue(ExpenseTheme.FIXED).map { it.name to it.planned })
		assertEquals(listOf("Alimentation" to eur(320.0)), vDetails.getValue(ExpenseTheme.LIVING).map { it.name to it.planned })
	}

	/*
		Objectifs d'un mois écoulé figés avec les anciens thèmes : Logement et
		Crédit tombent tous deux dans Charges fixes et n'en font plus qu'un, de
		cible la somme des deux (sinon chacun serait comparé à toutes les
		charges fixes et paraîtrait dépassé) ; un mois sans doublon est inchangé.
	*/
	@Test
	fun pastGoalsByGroup()
	{
		val vOld    = MonthPlan("2026-09", "2026-09-01", listOf(
			MonthGoal("2026-09:DAILY", MonthGoalKind.SPENDING, eur(450.0), expenseThemeOf("DAILY")),
			MonthGoal("2026-09:HOUSING", MonthGoalKind.SPENDING, eur(900.0), expenseThemeOf("HOUSING")),
			MonthGoal("2026-09:CREDIT", MonthGoalKind.SPENDING, eur(650.0), expenseThemeOf("CREDIT")),
			MonthGoal("2026-09:EPARGNE", MonthGoalKind.SAVING, eur(200.0))
		))																						// objectifs figés de septembre
		val vPlan   = monthPlans(listOf(vOld), Budget(), DataSet(listOf(kChecking), kCats, emptyList(), emptyList(), emptyList(), emptyList()), kToday).single()	// relus par groupe
		assertEquals(listOf("2026-09:FIXED" to eur(1_550.0), "2026-09:DAILY" to eur(450.0), "2026-09:EPARGNE" to eur(200.0)), vPlan.goals.map { it.id to it.target })
		assertEquals(listOf("Charges fixes", "Vie courante", "Investissements"), vPlan.goals.map { it.label })
		assertEquals(vPlan, vPlan.byGroup())
	}

	/*
		Catégories conseillées manquantes (noms comparés au singulier ou au
		pluriel) ; anciens thèmes et anciens libellés relus dans leur groupe ;
		ancien budget du PC (JSON) relu ; catégorie d'intérêts d'un crédit.
	*/
	@Test
	fun suggestionsAndLegacy()
	{
		assertTrue(sameName("Cadeau", "cadeaux"))
		assertFalse(sameName("Cadeaux", "Restaurants"))
		val vMissing = missingSuggestions(listOf("cadeau", "Alimentation", "Restaurant", "Logement")).map { it.name }	// conseillées absentes
		assertTrue("Vacances" in vMissing && "Assurances" in vMissing)
		assertTrue("Cadeaux" !in vMissing && "Restaurants" !in vMissing)
		assertEquals(ExpenseTheme.LIVING, expenseThemeOf("DAILY"))
		assertEquals(ExpenseTheme.FIXED, expenseThemeOf("Logement"))
		assertEquals(ExpenseTheme.FIXED, expenseThemeOf("CREDIT"))
		assertEquals(ExpenseTheme.PROJECTS, expenseThemeOf("Projets et occasions"))
		assertEquals(ExpenseTheme.LIVING, decodeBudget("""{"lines":[{"id":"1","section":"EXPENSE","name":"Courses","amount":100,"theme":"DAILY"}]}""").lines.single().theme)
		assertTrue(isLoanCategory("Crédit") && isLoanCategory("Prêts") && !isLoanCategory("Prêt-à-porter"))
	}
}
