package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.onNodeWithContentDescription
import fr.maubin.patrimoineplus.data.budgetOf
import fr.maubin.patrimoineplus.data.demo.kDemoPartnerId
import fr.maubin.patrimoineplus.domain.calc.kDefaultProfileId
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import fr.maubin.patrimoineplus.data.edit.EditResult
import fr.maubin.patrimoineplus.data.backup.ThemeDto
import fr.maubin.patrimoineplus.desktop.ui.components.SankeyExportDialog
import fr.maubin.patrimoineplus.desktop.ui.components.SankeyStyle
import fr.maubin.patrimoineplus.ui.theme.ColorTheme
import fr.maubin.patrimoineplus.ui.theme.DeskTheme
import fr.maubin.patrimoineplus.ui.budget.cashFlow
import fr.maubin.patrimoineplus.ui.budget.compareBudget
import fr.maubin.patrimoineplus.ui.budget.investmentMembers
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isPopup
import fr.maubin.patrimoineplus.ui.budget.normalized
import androidx.compose.ui.test.hasContentDescription

/*
	Budget prévisionnel dans l'interface du PC (sans écran), page de
	planification : diagramme de cashflow regroupé par thème, montants sans
	réel ni écart, ajout d'une ligne, budget enregistré et relu au lancement
	suivant ; captures pour relecture.
*/
class BudgetUiTest
{
	@get:Rule
	val fCompose = createComposeRule()											// interface testée

	@get:Rule
	val fTemp = TemporaryFolder()													// réglages jetables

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
		val vScene = ImageComposeScene(width = 1440, height = 1900, density = Density(1f)) { App(inApp) { null } }	// scène hors écran
		vScene.render()
		File("build/captures-desktop").mkdirs()
		File("build/captures-desktop/$inName.png").writeBytes(vScene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		vScene.close()
	}

	/*
		Budget de la démonstration : écran et schéma ; cinq groupes de dépenses,
		une ligne par catégorie (montant prévu saisi), ancienne ligne libre
		rattachée à une catégorie, groupe d'une catégorie changé par son menu ;
		budget rangé dans le fichier d'échange.
	*/
	@Test
	fun budgetScreen()
	{
		val vApp  = demo()																// démonstration
		val vData = vApp.workspace.value.data											// données
		val vCat  = { inName: String -> vData.categories.single { it.name == inName }.id }	// catégorie par nom
		vApp.setBudget(Budget(listOf(
			BudgetLine("1", BudgetSection.INCOME, "Salaire", 320_000, categoryId = vCat("Salaire")),
			BudgetLine("2", BudgetSection.EXPENSE, "Loyer", 95_000, categoryId = vCat("Logement")),
			BudgetLine("3", BudgetSection.EXPENSE, "Courses", 45_000, categoryId = vCat("Alimentation")),
			BudgetLine("4", BudgetSection.EXPENSE, "Transport", 12_000, categoryId = vCat("Transport")),
			BudgetLine("5", BudgetSection.EXPENSE, "Loisirs", 15_000, categoryId = vCat("Loisirs")),		// ancien budget : thème tiré de la catégorie
			BudgetLine("8", BudgetSection.EXPENSE, "Crédit auto", 20_000, theme = ExpenseTheme.FIXED),
			BudgetLine("6", BudgetSection.INVESTMENT, "Livret A", 50_000, accountId = vData.accounts.first { it.name == "Livret A" }.id),
			BudgetLine("7", BudgetSection.INVESTMENT, "PEA", 40_000, accountId = vData.accounts.first { it.name == "PEA" }.id)
		)))
		vApp.show(Screen.BUDGET)
		capture(vApp, "17-budget")
		vApp.setAppearance(ThemeMode.DARK)
		capture(vApp, "17-budget-sombre")
		vApp.setAppearance(ThemeMode.LIGHT)
		fCompose.setContent { App(vApp) { null } }
		fCompose.onNodeWithText("Budget prévisionnel").assertExists()
		fCompose.onNodeWithText("Cashflow").assertExists()
		listOf("Réel du mois", "Écart", "Prévu", "Montant", "Thème").forEach { assertTrue(it, fCompose.onAllNodesWithText(it).fetchSemanticsNodes().isEmpty()) }	// ni suivi ni en-têtes de colonnes
		ExpenseTheme.entries.forEach { assertTrue(it.label, fCompose.onAllNodesWithText(it.label).fetchSemanticsNodes().isNotEmpty()) }	// les cinq groupes de dépenses
		assertEquals(95_000L, vApp.budget.value.plannedFor(vCat("Logement")))			// ligne « Loyer » de la catégorie Logement : son montant prévu
		fCompose.onNodeWithText("Crédit auto").performScrollTo().assertExists()
		fCompose.onAllNodesWithText("à rattacher à une catégorie").fetchSemanticsNodes().let { assertEquals(1, it.size) }	// ligne libre sans catégorie
		fCompose.onNode(hasSetTextAction() and hasAnyAncestor(hasContentDescription("Prévu pour Abonnements"))).performScrollTo().performTextInput("30")	// montant prévu d'une catégorie
		fCompose.waitForIdle()
		assertEquals(3_000L, vApp.budget.value.plannedFor(vCat("Abonnements")))
		File("build/captures-desktop/17-budget-ligne-vide.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(fCompose.onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)	// lignes des catégories et montants alignés
		fCompose.onNodeWithContentDescription("Rattacher Crédit auto").performScrollTo().performClick()
		fCompose.waitForIdle()
		fCompose.onNode(hasText("Crédit") and hasAnyAncestor(isPopup())).performScrollTo().performClick()
		fCompose.waitForIdle()
		assertEquals(20_000L, vApp.budget.value.plannedFor(vCat("Crédit")))				// rattachée : montant de la catégorie Crédit
		assertTrue(vApp.budget.value.lines.none { it.section == BudgetSection.EXPENSE && it.categoryId == null })
		fCompose.onNodeWithContentDescription("Groupe de Loisirs").performScrollTo().performClick()
		fCompose.waitForIdle()
		fCompose.onNode(hasText("Projets et occasions") and hasAnyAncestor(isPopup())).performClick()
		fCompose.waitForIdle()
		assertEquals(ExpenseTheme.PROJECTS, vApp.budget.value.themeOf(vCat("Loisirs"), "Loisirs"))	// groupe choisi
		assertEquals(vApp.budget.value, vApp.currentFile().budgetOf().normalized(vApp.workspace.value.data.categories))	// rangé dans les données (fichier d'échange)
	}
	/*
		Investissements par membre (démonstration à deux profils) : un groupe
		par membre avec son total et son « + », schéma « Investissements ·
		Alex » ; une ligne change de membre par son menu. Capture
		`32-budget-membres.png`.
	*/
	@Test
	fun investmentsByMember()
	{
		val vApp = demo()																	// démonstration à deux profils
		vApp.setBudget(Budget(listOf(
			BudgetLine("1", BudgetSection.INCOME, "Salaires", 520_000),
			BudgetLine("2", BudgetSection.INVESTMENT, "Livret A", 30_000),
			BudgetLine("3", BudgetSection.INVESTMENT, "PEA d'Alex", 20_000, profileId = kDemoPartnerId)
		)))
		vApp.show(Screen.BUDGET)
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Commun à toute la famille").assertExists()
		fCompose.onNodeWithContentDescription("Ajouter une ligne à Alex").assertExists()
		fCompose.onNodeWithContentDescription("Cashflow", substring = true).assertTextOrDescription("Investissements · Alex")
		capture(vApp, "32-budget-membres")
		fCompose.onAllNodesWithContentDescription("Changer de membre").onLast().performScrollTo().performClick()	// ligne de Moi (membres par nom : Alex, puis Moi)
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Passer à Alex").performClick()
		fCompose.waitForIdle()
		assertEquals(kDemoPartnerId, vApp.budget.value.lines.single { it.id == "2" }.profileId)
		fCompose.onNodeWithContentDescription("Ajouter une ligne à Moi").performScrollTo().performClick()
		fCompose.waitForIdle()
		assertEquals(kDefaultProfileId, vApp.budget.value.lines.last().profileId)
	}

	/*
		Vérifie qu'un nœud porte un texte dans sa description.
		inText : texte attendu
	*/
	private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertTextOrDescription(inText: String)
	{
		assertTrue(fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].any { it.contains(inText) })
	}
	/*
		Export du cashflow en image : « Exporter » ouvre la prévisualisation
		(apparence de l'appli proposée) ; sombre, effet verre et thème
		enregistré choisis ; « Exporter… » : nom proposé, PNG écrit (largeur
		fixe en double résolution, fond sombre), message de réussite. Captures
		`33-*.png` (fenêtre et image exportée).
	*/
	@Test
	fun exportCashflowImage()
	{
		val vApp    = demo()																// démonstration à deux profils
		vApp.setBudget(Budget(listOf(
			BudgetLine("1", BudgetSection.INCOME, "Salaires", 520_000),
			BudgetLine("2", BudgetSection.EXPENSE, "Courses", 60_000, theme = ExpenseTheme.LIVING),
			BudgetLine("3", BudgetSection.EXPENSE, "Loyer", 110_000, theme = ExpenseTheme.FIXED),
			BudgetLine("4", BudgetSection.INVESTMENT, "Livret A", 30_000),
			BudgetLine("5", BudgetSection.INVESTMENT, "PEA d'Alex", 20_000, profileId = kDemoPartnerId)
		)))
		vApp.edit { EditResult.Done(it.copy(themes = it.themes + ThemeDto("t1", "Océan", listOf("#1F6FB2", "#2A9D8F", "#E9C46A", "#E76F51", "#8E7DBE"), 0))) }
		vApp.show(Screen.BUDGET)
		val vTarget = File("build/captures-desktop/33-cashflow-export.png").absoluteFile	// image exportée
		vTarget.delete()
		var vProposed = ""																	// nom proposé
		fCompose.setContent { App(vApp, inOnPickSave = { inName -> vProposed = inName; vTarget.toPath() }) { null } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Exporter").performScrollTo().performClick()
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Exporter le cashflow").assertExists()
		fCompose.onNodeWithText("Monochrome").assertDoesNotExist()						// un seul style : pas de thème à choisir
		fCompose.onNodeWithText("Sombre").performClick()
		fCompose.onNodeWithText("Océan").performClick()
		fCompose.waitUntil(10_000) { Thread.sleep(200); true }
		fCompose.waitForIdle()
		captureDialog(vApp)
		fCompose.onNodeWithText("Exporter…").performClick()
		fCompose.waitForIdle()
		assertEquals("cashflow-budget-2026-10.png", vProposed)
		assertEquals("Image enregistrée : ${vTarget.toPath()}", vApp.notice.value)
		val vImage = org.jetbrains.skia.Image.makeFromEncoded(vTarget.readBytes())		// image relue
		assertEquals(2400, vImage.width)
		assertTrue(vImage.height in 600..2400)
		val vPixel = org.jetbrains.skia.Bitmap.makeFromImage(vImage).getColor(10, 10)		// coin de l'image : fond sombre
		assertTrue((vPixel shr 16 and 0xFF) < 80)
		fCompose.onNodeWithText("Exporter le cashflow").assertDoesNotExist()
	}
	/*
		Fenêtre de prévisualisation rendue seule, en grand (relecture
		humaine) : sombre, effet verre, thème « Océan ».
		inApp : contrôleur (budget et thèmes)
	*/
	private fun captureDialog(inApp: DesktopController)
	{
		val vData    = inApp.workspace.value.data											// données
		val vDiagram = cashFlow(compareBudget(inApp.budget.value, vData, java.time.YearMonth.of(2026, 10)), false, investmentMembers(inApp.budget.value, vData.accounts, vData.profiles))	// schéma
		val vStyle   = SankeyStyle(true, ColorTheme.COLORFUL, true, vData.themes.first(), false)	// apparence choisie
		val vScene   = ImageComposeScene(width = 1440, height = 900, density = Density(1f)) {
			DeskTheme(inDarkTheme = false, inColorTheme = ColorTheme.MONOCHROME) {
				SankeyExportDialog(vDiagram, "Budget", "Budget prévisionnel : cashflow mensuel", vStyle, vData.themes, {}, {})
			}
		}																					// scène hors écran
		repeat(20) { inFrame -> vScene.render(inFrame * 100_000_000L); Thread.sleep(100) }	// aperçu calculé en arrière-plan
		File("build/captures-desktop/33-cashflow-apercu.png").writeBytes(vScene.render(3_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		vScene.close()
	}
}
