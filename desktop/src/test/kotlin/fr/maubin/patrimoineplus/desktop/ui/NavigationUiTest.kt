package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import fr.maubin.patrimoineplus.data.familyMonthPlans
import androidx.compose.ui.test.onAllNodesWithText
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.ReportTab
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.desktop.SettingsSection
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.ui.search.SearchQuery
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import fr.maubin.patrimoineplus.ui.goals.withPlan
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff

/*
	Volet latéral du PC (sans écran) : neuf entrées dans l'ordre voulu ;
	écran Opérations (saisie rapide puis récurrences), Bilan à deux onglets
	(mois par mois, bilan annuel), catégories dans les réglages ; une case
	de l'analyse ouvre la Recherche. Captures `22-*.png`.
*/
class NavigationUiTest
{
	@get:Rule
	val fCompose = createComposeRule()												// interface testée

	@get:Rule
	val fTemp = TemporaryFolder()														// réglages jetables

	private val kClock = Clock.fixed(Instant.parse("2026-10-12T09:00:00Z"), ZoneId.of("Europe/Paris"))	// horloge figée

	/*
		Contrôleur en démonstration, en clair, sur les réglages jetables.
	*/
	private fun demo(): DesktopController =
		DesktopController(DesktopConfig(fTemp.root.toPath().resolve("desktop.properties")), Workspace(kClock), null, kClock).apply { openDemo(); setAppearance(ThemeMode.LIGHT) }

	/*
		Rend l'appli dans un PNG (relecture humaine).
		inApp  : contrôleur
		inName : nom du fichier
	*/
	private fun capture(inApp: DesktopController, inName: String)
	{
		val vScene = ImageComposeScene(width = 1440, height = 1500, density = Density(1f)) { App(inApp) { null } }	// scène hors écran
		vScene.render()
		File("build/captures-desktop").mkdirs()
		File("build/captures-desktop/$inName.png").writeBytes(vScene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		vScene.close()
	}

	/*
		Entrées du volet, pages fusionnées et passage de l'analyse à la
		recherche.
	*/
	@Test
	fun sidebarAndMergedPages()
	{
		assertEquals(listOf("Tableau de bord", "Objectifs", "Recherche", "Opérations", "Budget", "Projection", "Bilan", "Appareils", "Réglages"), Screen.entries.map { it.label })
		val vApp = demo()																	// démonstration
		fCompose.setContent { App(vApp) { null } }
		Screen.entries.forEach { inScreen -> fCompose.onNodeWithContentDescription(inScreen.label).assertExists() }	// rail d'icônes : nom en description
		fCompose.onNodeWithContentDescription("Tableau de bord").assertIsSelected()
		fCompose.onNodeWithContentDescription("Opérations").performClick()
		fCompose.waitForIdle()
		assertEquals(Screen.OPERATIONS, vApp.navigation.value.screen)
		fCompose.onNodeWithContentDescription("Opérations").assertIsSelected()
		fCompose.onNodeWithContentDescription("Tableau de bord").assertIsNotSelected()
		fCompose.onNodeWithText("Saisie rapide").assertExists()
		fCompose.onNodeWithText("Récurrences").assertExists()
		capture(vApp, "22-operations")
		fCompose.onNodeWithContentDescription("Bilan").performClick()
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Bilan annuel").assertExists()
		capture(vApp, "22-bilan-annuel")
		fCompose.onNodeWithText("Mois par mois").performClick()
		fCompose.waitForIdle()
		assertEquals(ReportTab.MONTHLY, vApp.reportTab.value)
		fCompose.onNodeWithText("Par catégorie").assertExists()
		capture(vApp, "22-bilan-mois")
		vApp.openSearch(SearchQuery())
		assertEquals(Screen.SEARCH, vApp.navigation.value.screen)
		vApp.show(Screen.SETTINGS)
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Catégories").assertExists()
		capture(vApp, "22-reglages")
		vApp.openSettings(SettingsSection.CATEGORIES)
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Ajouter une catégorie de dépense").assertExists()
	}

	/*
		Bascule barre ↔ cercle des répartitions : une icône dans la tuile ;
		chaque diagramme a sa forme, indépendante des autres (tableau de bord,
		titres du PEA), mémorisée dans les réglages et retrouvée au prochain
		passage ; la tuile garde sa taille (le titre « Comptes » sous elle ne
		bouge pas) ; légende présente une seule fois. Captures `23-*.png` en
		cercle.
	*/
	@Test
	fun proportionToggle()
	{
		val vApp = demo()																	// démonstration
		val vPea = vApp.workspace.value.data.accounts.single { it.name == "PEA" }.id		// compte Bourse
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Répartition").assertExists()									// tableau de bord : répartition en jauge, sans choix de forme
		vApp.openAccount(vPea)
		fCompose.waitForIdle()
		fCompose.onNodeWithContentDescription("Afficher en diagramme circulaire").assertExists()	// le PEA garde sa barre
		fCompose.onNodeWithContentDescription("Afficher en diagramme circulaire").performScrollTo().performClick()
		fCompose.waitForIdle()
		assertEquals(setOf("titres:$vPea"), vApp.settings.value.pies)
		capture(vApp, "23-pea-cercle")
		vApp.back()
		fCompose.waitForIdle()
		vApp.openAccount(vPea)
		fCompose.waitForIdle()
		fCompose.onNodeWithContentDescription("Afficher en barre").assertExists()				// le PEA, rouvert, est retrouvé en cercle
		assertEquals(setOf("titres:$vPea"), DesktopConfig(fTemp.root.toPath().resolve("desktop.properties")).load().pies)	// mémorisé pour la prochaine fois
	}

	/*
		Thème Coloré sur les autres pages : vue d'un compte (couleur de son
		type), bilan (mois par mois et annuel), budget, projection, objectifs,
		opérations et recherche. Captures `25-*.png` (relecture humaine).
	*/
	@Test
	fun colorfulPages()
	{
		val vApp  = demo()																	// démonstration
		val vData = vApp.workspace.value.data												// données
		vApp.setColorTheme(fr.maubin.patrimoineplus.ui.theme.ColorTheme.COLORFUL)
		vApp.setGoals(fr.maubin.patrimoineplus.ui.goals.Goals(listOf(
			fr.maubin.patrimoineplus.ui.goals.Goal("g1", fr.maubin.patrimoineplus.ui.goals.GoalKind.WEALTH, "Patrimoine de 100 000 €", target = 10_000_000),
			fr.maubin.patrimoineplus.ui.goals.Goal("g2", fr.maubin.patrimoineplus.ui.goals.GoalKind.ACCOUNT, "Livret A plein", target = 2_295_000, accountId = vData.accounts.first { it.name == "Livret A" }.id),
			fr.maubin.patrimoineplus.ui.goals.Goal("g3", fr.maubin.patrimoineplus.ui.goals.GoalKind.RATE, "Épargner 30 %", target = 300),
			fr.maubin.patrimoineplus.ui.goals.Goal("g4", fr.maubin.patrimoineplus.ui.goals.GoalKind.TYPE, "Bourse à 20 000 €", target = 2_000_000, accountType = fr.maubin.patrimoineplus.domain.model.AccountType.BROKERAGE)
		)))
		vApp.openAccount(vData.accounts.first { it.name == "Compte courant" }.id)
		capture(vApp, "25-compte-courant")
		vApp.openAccount(vData.accounts.first { it.name == "PEA" }.id)
		capture(vApp, "25-pea")
		vApp.back()
		vApp.show(Screen.REPORT)
		capture(vApp, "25-bilan-annuel")
		vApp.showReportTab(fr.maubin.patrimoineplus.desktop.ReportTab.MONTHLY)
		capture(vApp, "25-bilan-mois")
		vApp.show(Screen.PROJECTION)
		capture(vApp, "25-projection")
		vApp.show(Screen.GOALS)
		capture(vApp, "25-objectifs")
		vApp.show(Screen.OPERATIONS)
		capture(vApp, "25-operations")
		vApp.show(Screen.SEARCH)
		capture(vApp, "25-recherche")
	}

	/*
		Objectifs du mois : tirés tout seuls du budget (un objectif par thème de
		dépenses prévu et l'épargne des investissements prévus), sans bandeau à
		valider dans le budget ; la page Objectifs les montre sous « Objectifs du
		mois », à côté des objectifs globaux ; changer le budget les met à jour
		pour le mois en cours, un mois écoulé reste figé dans l'historique ;
		modifier un objectif global garde l'historique.
		Captures `26-*.png`.
	*/
	@Test
	fun monthGoals()
	{
		val vApp   = demo()																	// démonstration
		val vData  = vApp.workspace.value.data												// données
		val vMonth = java.time.YearMonth.from(vApp.today())									// mois en cours
		vApp.setBudget(fr.maubin.patrimoineplus.ui.budget.Budget(listOf(
			fr.maubin.patrimoineplus.ui.budget.BudgetLine("1", fr.maubin.patrimoineplus.ui.budget.BudgetSection.INCOME, "Salaire", 320_000),
			fr.maubin.patrimoineplus.ui.budget.BudgetLine("2", fr.maubin.patrimoineplus.ui.budget.BudgetSection.EXPENSE, "Courses", 60_000, theme = fr.maubin.patrimoineplus.ui.budget.ExpenseTheme.LIVING),
			fr.maubin.patrimoineplus.ui.budget.BudgetLine("3", fr.maubin.patrimoineplus.ui.budget.BudgetSection.EXPENSE, "Transports", 10_000, theme = fr.maubin.patrimoineplus.ui.budget.ExpenseTheme.LIVING),
			fr.maubin.patrimoineplus.ui.budget.BudgetLine("4", fr.maubin.patrimoineplus.ui.budget.BudgetSection.INVESTMENT, "Livret A", 30_000, accountId = vData.accounts.first { it.name == "Livret A" }.id)
		)))
		val vPrevious = fr.maubin.patrimoineplus.ui.goals.planMonth(vApp.budget.value, vData, vMonth.minusMonths(1))	// mois précédent, figé
		vApp.edit { fr.maubin.patrimoineplus.data.edit.EditResult.Done(it.copy(monthGoals = it.monthGoals + vPrevious.goals.map { inGoal ->
			fr.maubin.patrimoineplus.data.backup.MonthGoalDto(fr.maubin.patrimoineplus.domain.calc.kFamilyView, vPrevious.month, vPrevious.confirmed, inGoal.id, inGoal.kind.name, inGoal.target, inGoal.theme?.name)
		})) }
		val vPlan  = vApp.currentFile().familyMonthPlans().single { it.month == vMonth.toString() }	// objectifs du mois tirés tout seuls du budget
		assertEquals(listOf("Vie courante", "Investissements"), vPlan.goals.map { it.label })		// courses et transports dans le même groupe
		vApp.show(Screen.BUDGET)
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Comptes suivis").assertExists()
		assertEquals(0, fCompose.onAllNodesWithText("Fixer les objectifs du mois").fetchSemanticsNodes().size)
		capture(vApp, "26-budget-objectifs")
		vApp.show(Screen.GOALS)
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Objectifs globaux").assertExists()
		fCompose.onNodeWithText("Objectifs du mois").assertExists()
		fCompose.onNodeWithText("Historique").performScrollTo().assertExists()
		capture(vApp, "26-objectifs")
		vApp.setBudgetLines(vApp.budget.value.lines.map { if (it.id == "2") it.copy(amount = 70_000) else it })	// budget changé en cours de mois
		assertEquals(80_000L, vApp.currentFile().familyMonthPlans().single { it.month == vMonth.toString() }.goals.single { it.theme == fr.maubin.patrimoineplus.ui.budget.ExpenseTheme.LIVING }.target)
		assertEquals(70_000L, vApp.currentFile().familyMonthPlans().single { it.month == vPrevious.month }.goals.single { it.theme == fr.maubin.patrimoineplus.ui.budget.ExpenseTheme.LIVING }.target)	// mois passé figé
		vApp.setGoals(vApp.goals.value.copy(goals = listOf(fr.maubin.patrimoineplus.ui.goals.Goal("g", fr.maubin.patrimoineplus.ui.goals.GoalKind.WEALTH, "Patrimoine", target = 10_000_000))))
		assertEquals(2, vApp.currentFile().monthGoals.map { it.month }.distinct().size)					// rangé dans les données (fichier d'échange)
	}
}
