package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.SaveChooser
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.budgetScope
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asSkiaBitmap

/*
	Budget global du PC : comptes suivis choisis par leurs pastilles (retour au
	choix par défaut), groupe d'une catégorie changé par le menu de sa ligne (et rendu
	à celui de son nom), détail des dépenses d'un objectif du mois déplié,
	enregistrement qui demande avant de remplacer un fichier existant ;
	captures `build/captures-brume/budget-comptes.png`, `budget-groupes.png` et `objectifs-detail.png`.
*/
class BudgetScopeUiTest
{
	@get:Rule
	val fCompose = createComposeRule()											// interface testée

	@get:Rule
	val fTemp = TemporaryFolder()													// réglages et fichiers jetables

	private val kClock = Clock.fixed(Instant.parse("2026-10-12T09:00:00Z"), ZoneId.of("Europe/Paris"))	// horloge figée

	/*
		Contrôleur de démonstration relié à des réglages jetables, avec un
		budget (courses, sorties, épargne sur le premier livret).
	*/
	private fun demo(): DesktopController =
		DesktopController(DesktopConfig(fTemp.root.toPath().resolve("desktop.properties")), Workspace(kClock), null).apply {
			openDemo()
			setAppearance(ThemeMode.LIGHT)
			val vSaving = workspace.value.data.accounts.first { it.type == AccountType.SAVINGS }	// livret
			setBudget(Budget(listOf(
				BudgetLine("1", BudgetSection.INCOME, "Salaire", 320_000),
				BudgetLine("2", BudgetSection.EXPENSE, "Courses", 60_000, theme = ExpenseTheme.LIVING),
				BudgetLine("3", BudgetSection.EXPENSE, "Sorties", 15_000, theme = ExpenseTheme.PLEASURE),
				BudgetLine("4", BudgetSection.INVESTMENT, "Livret", 30_000, accountId = vSaving.id)
			)))
		}

	/*
		Rend l'appli en PNG.
		inApp  : contrôleur
		inName : nom du fichier
	*/
	private fun capture(
		inApp  : DesktopController,
		inName : String
	)
	{
		val vDir   = File("build/captures-brume").apply { mkdirs() }						// dossier des captures
		val vScene = ImageComposeScene(width = 1440, height = 900, density = Density(1f)) { App(inApp) { null } }	// scène hors écran
		vScene.render()
		File(vDir, "$inName.png").writeBytes(vScene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		vScene.close()
	}

	/*
		Capture de la fenêtre de test, telle qu'affichée (défilement compris).
		inName : nom du fichier
	*/
	private fun shot(inName: String)
	{
		File("build/captures-brume").apply { mkdirs() }.resolve("$inName.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(fCompose.onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
	}

	/*
		Comptes suivis : un clic sur une pastille la suit (choix enregistré),
		« Par défaut » revient aux comptes courants joints ; domaine d'une
		catégorie changé par son menu, puis rendu à celui de son nom.
	*/
	@Test
	fun scopeAndDomains()
	{
		val vApp      = demo()																// démonstration
		val vData     = vApp.workspace.value.data											// données
		val vChecking = vData.accounts.first { it.type == AccountType.CHECKING && !it.archived && it.owners.size < 2 }	// compte courant non joint
		val vCategory = vData.categories.first { it.kind == CategoryKind.EXPENSE && !it.archived && themeOfCategory(it.name) != ExpenseTheme.PLEASURE }	// catégorie hors Plaisirs
		vApp.show(Screen.BUDGET)
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		val vDefault  = budgetScope(vApp.budget.value, vData.accounts)						// choix par défaut
		assertFalse(vDefault.chosen)
		fCompose.onNodeWithContentDescription("Suivre ${vChecking.name}").performScrollTo().performClick()
		fCompose.waitForIdle()
		assertTrue(vChecking.id in vApp.budget.value.accounts)
		assertTrue(vChecking.id in budgetScope(vApp.budget.value, vData.accounts).accounts.orEmpty())
		fCompose.onNodeWithText("Par défaut").performClick()
		fCompose.waitForIdle()
		assertEquals(emptyList<String>(), vApp.budget.value.accounts)
		fCompose.onNodeWithContentDescription("Groupe de ${vCategory.name}").performScrollTo().performClick()
		fCompose.waitForIdle()
		fCompose.onNode(hasText("Plaisirs") and hasAnyAncestor(isPopup())).performClick()
		fCompose.waitForIdle()
		assertEquals(ExpenseTheme.PLEASURE, vApp.budget.value.domains[vCategory.id])
		assertEquals(ExpenseTheme.PLEASURE, vApp.currentFile().budgetDomains.single().theme.let { fr.maubin.patrimoineplus.ui.budget.expenseThemeOf(it) })
		assertEquals(4, vApp.budget.value.lines.size)											// lignes gardées
		capture(vApp, "budget-comptes")
		fCompose.onNodeWithContentDescription("Groupe de ${vCategory.name}").performScrollTo()
		fCompose.waitForIdle()
		shot("budget-groupes")
		vApp.setBudgetDomain(vCategory.id, null)
		assertTrue(vApp.budget.value.domains.isEmpty())
	}

	/*
		Objectifs du mois : tirés du budget sans rien valider ; le détail par
		catégorie d'un objectif de dépense se déplie et ouvre les opérations
		d'une catégorie dans la recherche.
	*/
	@Test
	fun goalDetail()
	{
		val vApp = demo()																	// démonstration
		vApp.setBudgetAccounts(vApp.workspace.value.data.accounts.filter { it.type == AccountType.CHECKING }.map { it.id })	// tous les comptes courants
		vApp.show(Screen.GOALS)
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		fCompose.onAllNodesWithText("Détail par catégorie", substring = true).onFirst().performScrollTo().performClick()
		fCompose.waitForIdle()
		val vName = vApp.workspace.value.data.categories.first { it.kind == CategoryKind.EXPENSE && themeOfCategory(it.name) == ExpenseTheme.LIVING && fCompose.onAllNodesWithText(it.name).fetchSemanticsNodes().isNotEmpty() }.name	// catégorie affichée
		fCompose.onAllNodes(hasText(vName) and hasClickAction()).onFirst().performScrollTo()
		fCompose.waitForIdle()
		shot("objectifs-detail")
		fCompose.onAllNodes(hasText(vName) and hasClickAction()).onFirst().performClick()
		fCompose.waitForIdle()
		assertEquals(Screen.SEARCH, vApp.navigation.value.screen)
	}

	/*
		Enregistrement : un nom sans extension la reçoit ; un fichier existant
		n'est remplacé qu'après confirmation (refus : le sélecteur reste
		ouvert) ; un nouveau fichier ne demande rien.
	*/
	@Test
	fun replaceConfirmation()
	{
		val vExisting = fTemp.newFile("cashflow.png")											// fichier déjà là
		var vAsked    = 0																	// confirmations demandées
		var vAnswer   = false																	// réponse donnée
		var vApproved = 0																	// choix validés
		val vChooser  = SaveChooser("png") { vAsked++; vAnswer }.apply { addActionListener { if (it.actionCommand == javax.swing.JFileChooser.APPROVE_SELECTION) vApproved++ } }	// sélecteur
		assertEquals(vExisting, vChooser.target(File(fTemp.root, "cashflow")))
		vChooser.selectedFile = File(fTemp.root, "cashflow")
		vChooser.approveSelection()
		assertEquals(1 to 0, vAsked to vApproved)
		vAnswer = true
		vChooser.approveSelection()
		assertEquals(2 to 1, vAsked to vApproved)
		vChooser.selectedFile = File(fTemp.root, "nouveau.png")
		vChooser.approveSelection()
		assertEquals(2 to 2, vAsked to vApproved)
	}
}
