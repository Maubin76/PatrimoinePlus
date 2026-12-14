package fr.maubin.patrimoineplus.ui

import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.domain.eur
import fr.maubin.patrimoineplus.domain.kChecking
import fr.maubin.patrimoineplus.domain.kGroceries
import fr.maubin.patrimoineplus.domain.kLeisure
import fr.maubin.patrimoineplus.domain.kLivret
import fr.maubin.patrimoineplus.domain.kSalary
import fr.maubin.patrimoineplus.domain.standard
import fr.maubin.patrimoineplus.domain.transfer
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.cashFlow
import fr.maubin.patrimoineplus.ui.budget.compareBudget
import fr.maubin.patrimoineplus.ui.budget.decodeBudget
import fr.maubin.patrimoineplus.ui.budget.encodeBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import fr.maubin.patrimoineplus.ui.budget.investmentMember
import fr.maubin.patrimoineplus.ui.budget.investmentMembers
import fr.maubin.patrimoineplus.domain.model.Profile
import fr.maubin.patrimoineplus.domain.model.Account
import fr.maubin.patrimoineplus.domain.model.Ownership
import fr.maubin.patrimoineplus.domain.model.AccountType

/*
	Budget prévisionnel (appli PC) : totaux, comparaison au réel du mois,
	diagramme de cashflow équilibré, fichier.
*/
class BudgetTest
{
	private val kBudget = Budget(listOf(
		BudgetLine("1", BudgetSection.INCOME, "Salaire", eur(3_000.0), categoryId = kSalary.id),
		BudgetLine("2", BudgetSection.INCOME, "Prime", eur(200.0)),
		BudgetLine("3", BudgetSection.EXPENSE, "Courses", eur(450.0), theme = ExpenseTheme.LIVING),
		BudgetLine("4", BudgetSection.EXPENSE, "Loyer", eur(1_000.0), theme = ExpenseTheme.FIXED),
		BudgetLine("5", BudgetSection.INVESTMENT, "Livret A", eur(500.0), accountId = kLivret.id)
	))																					// budget

	/*
		Totaux par rubrique et reste prévu.
	*/
	@Test
	fun totals()
	{
		assertEquals(eur(3_200.0), kBudget.total(BudgetSection.INCOME))
		assertEquals(eur(1_450.0), kBudget.total(BudgetSection.EXPENSE))
		assertEquals(eur(1_250.0), kBudget.remaining)
	}

	/*
		Réel du mois : catégorie d'une entrée, versements reçus par le compte
		suivi ; dépenses par thème (catégories du thème, remboursement déduit),
		pas sur leurs lignes ; autres mois ignorés.
	*/
	@Test
	fun comparedToActual()
	{
		val vData = DataSet(listOf(kChecking, kLivret), listOf(kGroceries, kSalary), emptyList(), listOf(
			standard("2026-10-01", kChecking, eur(3_100.0), kSalary),
			standard("2026-10-05", kChecking, eur(-300.0), kGroceries),
			standard("2026-10-08", kChecking, eur(20.0), kGroceries),
			standard("2026-09-05", kChecking, eur(-999.0), kGroceries),
			transfer("2026-10-10", kChecking, kLivret, eur(400.0))
		), emptyList(), emptyList())														// données
		val vView = compareBudget(kBudget, vData, YearMonth.of(2026, 10))				// budget comparé
		assertEquals(eur(3_100.0), vView.lines.single { it.line.id == "1" }.actual)
		assertNull(vView.lines.single { it.line.id == "3" }.actual)
		assertEquals(listOf(ExpenseTheme.FIXED, ExpenseTheme.LIVING), vView.themes.map { it.theme })	// groupes dans leur ordre
		assertEquals(eur(280.0), vView.themes[1].actual)
		assertEquals(eur(-170.0), vView.themes[1].gap)
		assertEquals(0L, vView.themes[0].actual)											// aucune charge fixe ce mois-ci
		assertEquals(eur(400.0), vView.lines.single { it.line.id == "5" }.actual)
		assertEquals(eur(3_100.0 - 280.0 - 400.0), vView.actualRemaining)
		val vReal = cashFlow(vView, inActual = true)										// diagramme du réel
		assertEquals(setOf("Vie courante", "Livret A", "Reste"), vReal.outputs.map { it.name }.toSet())	// charges fixes nulles : absentes du réel
		assertEquals(vReal.sources.sumOf { it.amount }, vReal.outputs.sumOf { it.amount })
	}

	/*
		Diagramme : sorties = entrées (reste ajouté) ; déficit ajouté aux
		sources quand les sorties dépassent les entrées ; lignes nulles ignorées.
	*/
	@Test
	fun cashFlowBalances()
	{
		val vPlan = cashFlow(compareBudget(kBudget, DataSet.kEmpty, YearMonth.of(2026, 10)), inActual = false)	// diagramme prévu
		assertEquals(eur(3_200.0), vPlan.total)
		assertFalse(vPlan.deficit)
		assertEquals("Reste", vPlan.outputs.last().name)
		assertEquals(eur(1_250.0), vPlan.outputs.last().amount)
		assertEquals(vPlan.sources.sumOf { it.amount }, vPlan.outputs.sumOf { it.amount })
		val vOver = Budget(kBudget.lines + BudgetLine("6", BudgetSection.EXPENSE, "Voyage", eur(2_000.0)) + BudgetLine("7", BudgetSection.EXPENSE, "Vide", 0))	// budget en déficit
		val vDeficit = cashFlow(compareBudget(vOver, DataSet.kEmpty, YearMonth.of(2026, 10)), inActual = false)	// diagramme en déficit
		assertTrue(vDeficit.deficit)
		assertEquals(eur(750.0), vDeficit.sources.single { it.name == "Déficit" }.amount)
		assertTrue(vDeficit.outputs.none { it.name == "Vide" || it.name == "Reste" })
	}

	/*
		Fichier : aller-retour exact ; fichier illisible = budget vide.
	*/
	@Test
	fun fileRoundTrip()
	{
		assertEquals(kBudget, decodeBudget(encodeBudget(kBudget)))
		assertEquals(Budget(), decodeBudget("pas du JSON"))
	}

	/*
		Thèmes : investissements en premier, puis dépenses par thème de la plus
		forte à la plus faible (détail trié), thème d'une seule ligne de son nom
		sans détail, reste en dernier ; ligne d'un ancien budget rangée d'après
		sa catégorie ; réel par thème d'après le nom des catégories.
	*/
	@Test
	fun groupsByTheme()
	{
		val vHousing = Category("logement", "Logement", "home", CategoryKind.EXPENSE)		// catégorie Logement
		val vLoan    = Category("pret", "Prêt immobilier", "bank", CategoryKind.EXPENSE)	// catégorie de crédit
		val vData    = DataSet(listOf(kChecking), listOf(vHousing, vLoan, kGroceries, kLeisure), emptyList(), listOf(
			standard("2026-10-03", kChecking, eur(-900.0), vHousing),
			standard("2026-10-04", kChecking, eur(-650.0), vLoan),
			standard("2026-10-05", kChecking, eur(-120.0), kGroceries),
			standard("2026-10-06", kChecking, eur(-80.0), kLeisure)
		), emptyList(), emptyList())														// opérations du mois
		val vBudget  = Budget(listOf(
			BudgetLine("1", BudgetSection.INCOME, "Salaire", eur(3_000.0)),
			BudgetLine("2", BudgetSection.EXPENSE, "Loyer", eur(850.0), theme = ExpenseTheme.FIXED),
			BudgetLine("3", BudgetSection.EXPENSE, "Électricité", eur(50.0), categoryId = vHousing.id),	// ancien budget : thème tiré de la catégorie
			BudgetLine("4", BudgetSection.EXPENSE, "Courses", eur(150.0), theme = ExpenseTheme.LIVING),
			BudgetLine("5", BudgetSection.EXPENSE, "Restaurants", eur(300.0), theme = ExpenseTheme.PLEASURE),
			BudgetLine("6", BudgetSection.EXPENSE, "Crédit", eur(650.0), theme = ExpenseTheme.FIXED),
			BudgetLine("7", BudgetSection.INVESTMENT, "Actions", eur(500.0)),
			BudgetLine("8", BudgetSection.INVESTMENT, "Crypto", eur(50.0))
		))																					// budget à thèmes
		val vView    = compareBudget(vBudget, vData, YearMonth.of(2026, 10))				// budget comparé
		val vDiagram = cashFlow(vView, inActual = false)									// diagramme prévu
		assertEquals(listOf("Investissements", "Charges fixes", "Plaisirs", "Vie courante", "Reste"), vDiagram.groups.map { it.name })
		assertEquals(listOf("Actions", "Crypto"), vDiagram.groups[0].items.map { it.name })
		assertEquals(listOf("Loyer", "Crédit", "Électricité"), vDiagram.groups[1].items.map { it.name })	// charges fixes : logement, crédit, électricité (catégorie Logement)
		assertEquals(listOf("Restaurants"), vDiagram.groups[2].items.map { it.name })			// ligne seule, d'un autre nom que son groupe
		assertEquals(listOf("Courses"), vDiagram.groups[3].items.map { it.name })
		assertEquals(vDiagram.total, vDiagram.groups.sumOf { it.amount })
		assertEquals(listOf(ExpenseTheme.FIXED, ExpenseTheme.LIVING, ExpenseTheme.PLEASURE), vView.themes.map { it.theme })	// ordre des groupes
		assertEquals(listOf(eur(900.0 + 650.0), eur(120.0), eur(80.0)), vView.themes.map { it.actual })	// logement et prêt, courses, loisirs
		val vReal    = cashFlow(vView, inActual = true)										// diagramme du réel
		assertEquals(listOf("Charges fixes", "Vie courante", "Plaisirs"), vReal.groups.map { it.name })	// salaire non suivi : déficit, pas de reste
		assertTrue(vReal.groups.all { it.items.isEmpty() })									// réel par thème, sans détail
		assertEquals(ExpenseTheme.LIVING, themeOfCategory("Transports"))
		assertEquals(ExpenseTheme.FIXED, themeOfCategory("abonnement"))
		assertEquals(ExpenseTheme.FIXED, themeOfCategory("Crédit auto"))
		assertEquals(ExpenseTheme.LIVING, themeOfCategory("Santé"))
		assertEquals(ExpenseTheme.PLEASURE, themeOfCategory("Loisirs"))
		assertEquals(ExpenseTheme.PLEASURE, themeOfCategory("plaisir"))
		assertEquals(ExpenseTheme.PLEASURE, themeOfCategory("Sorties & restaurants"))
		assertEquals(ExpenseTheme.MISC, themeOfCategory("Déplaisir"))						// « plaisir » au milieu d'un mot : nom inconnu
		assertEquals(ExpenseTheme.FIXED, themeOfCategory("Prêt immobilier"))
		assertEquals(ExpenseTheme.FIXED, themeOfCategory("Emprunts"))
		assertEquals(ExpenseTheme.PLEASURE, themeOfCategory("Prêt-à-porter"))				// vêtements, pas un crédit
		assertEquals(ExpenseTheme.MISC, themeOfCategory("Accréditation"))				// « crédit » au milieu d'un mot : nom inconnu
		assertEquals(ExpenseTheme.PROJECTS, themeOfCategory("Vacances"))
		assertEquals(ExpenseTheme.PROJECTS, themeOfCategory("Cadeaux de Noël"))
		assertEquals(ExpenseTheme.FIXED, themeOfCategory("Assurance habitation"))
		assertEquals(ExpenseTheme.PLEASURE, themeOfCategory("Restaurants"))
		assertEquals(ExpenseTheme.MISC, themeOfCategory("Animaux"))						// rien d'évocateur : Imprévus / Divers
	}
	/*
		Investissements par membre de la famille : membre choisi, sinon
		titulaire principal du compte suivi, sinon premier profil ; le
		cashflow fait un thème par membre ; un seul profil : un seul thème.
	*/
	@Test
	fun investmentsByMember()
	{
		val vMe      = Profile("moi", "Moi", 0)												// premier profil
		val vAlex    = Profile("alex", "Alex", 1)											// second profil
		val vPea     = Account("pea", "PEA", AccountType.BROKERAGE, owners = listOf(Ownership("alex", 100)))	// compte d'Alex
		val vJoint   = Account("joint", "Livret joint", AccountType.SAVINGS, owners = listOf(Ownership("moi", 50), Ownership("alex", 50)))	// compte à parts égales
		val vBudget  = Budget(listOf(
			BudgetLine("1", BudgetSection.INCOME, "Salaires", eur(4_000.0)),
			BudgetLine("2", BudgetSection.INVESTMENT, "PEA", eur(300.0), accountId = vPea.id),
			BudgetLine("3", BudgetSection.INVESTMENT, "Livret", eur(200.0), accountId = vJoint.id),
			BudgetLine("4", BudgetSection.INVESTMENT, "Assurance vie", eur(100.0), accountId = vPea.id, profileId = "moi"),
			BudgetLine("5", BudgetSection.INVESTMENT, "Crypto", eur(50.0))
		))																					// budget de la famille
		val vFamily  = listOf(vMe, vAlex)													// profils
		assertEquals(listOf("alex", "moi", "moi", "moi"), vBudget.lines.drop(1).map { investmentMember(it, listOf(vPea, vJoint), vFamily) })
		val vMembers = investmentMembers(vBudget, listOf(vPea, vJoint), vFamily)			// noms des membres
		val vDiagram = cashFlow(compareBudget(vBudget, DataSet.kEmpty, YearMonth.of(2026, 10)), inActual = false, inMembers = vMembers)	// diagramme prévu
		assertEquals(listOf("Investissements · Moi", "Investissements · Alex", "Reste"), vDiagram.groups.map { it.name })
		assertEquals(listOf("Livret", "Assurance vie", "Crypto"), vDiagram.groups[0].items.map { it.name })
		assertEquals(listOf("PEA"), vDiagram.groups[1].items.map { it.name })
		assertTrue(investmentMembers(vBudget, listOf(vPea), listOf(vMe)).isEmpty())	// un seul profil : pas de membres
		assertEquals(listOf("Investissements", "Reste"), cashFlow(compareBudget(vBudget, DataSet.kEmpty, YearMonth.of(2026, 10)), inActual = false).groups.map { it.name })
	}
}
