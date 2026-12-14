package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.desktop.SettingsSection
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.domain.calc.inDisplayOrder
import fr.maubin.patrimoineplus.domain.calc.kNameOrder
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/*
	Ordre alphabétique du PC : la démonstration s'ouvre par nom (comptes par
	type puis nom, catégories, actifs, profils de la vue) ; après une
	réorganisation, « Trier par nom » apparaît (comptes du tableau de bord,
	catégories d'une nature) et remet l'ordre alphabétique.
*/
class NameOrderUiTest
{
	@get:Rule
	val fCompose = createComposeRule()											// interface testée

	@get:Rule
	val fTemp = TemporaryFolder()													// réglages jetables

	private val kClock = Clock.fixed(Instant.parse("2026-10-12T09:00:00Z"), ZoneId.of("Europe/Paris"))	// horloge figée

	/*
		Contrôleur de démonstration relié à des réglages jetables.
	*/
	private fun demo(): DesktopController =
		DesktopController(DesktopConfig(fTemp.root.toPath().resolve("desktop.properties")), Workspace(kClock), null).apply { openDemo(); setAppearance(ThemeMode.LIGHT) }

	/*
		Démonstration par nom : comptes par type puis par nom, catégories et
		actifs par nom ; aucun bouton « Trier par nom » tant que rien n'est
		réorganisé.
	*/
	@Test
	fun demoIsByName()
	{
		val vApp  = demo()																	// démonstration
		val vData = vApp.workspace.value.data												// données
		assertEquals(vData.accounts.inDisplayOrder(), vData.accounts)
		assertEquals(vData.accounts.sortedWith(compareBy({ it.type.ordinal }, { 0 })).map { it.type }, vData.accounts.map { it.type })
		val vExpenses = vData.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.name }	// dépenses
		assertEquals(vExpenses.sortedWith(kNameOrder), vExpenses)
		assertEquals(vData.assets.map { it.name }.sortedWith(kNameOrder), vData.assets.map { it.name })
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		assertEquals(0, fCompose.onAllNodesWithText("Trier par nom").fetchSemanticsNodes().size)
	}

	/*
		Comptes réorganisés puis « Trier par nom » du tableau de bord ;
		catégories de dépense réorganisées puis « Trier par nom » de leur
		colonne.
	*/
	@Test
	fun sortBackByName()
	{
		val vApp = demo()																	// démonstration
		val vIds = vApp.workspace.value.data.accounts.map { it.id }						// ordre alphabétique
		vApp.edit { vApp.editor.reorderAccounts(it, vIds.reversed()) }
		assertEquals(vIds.reversed(), vApp.workspace.value.data.accounts.map { it.id })
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("Trier par nom").performScrollTo().performClick()
		fCompose.waitForIdle()
		assertEquals(vIds, vApp.workspace.value.data.accounts.map { it.id })
		assertTrue(vApp.currentFile().accounts.all { it.sortOrder == 0 })
		val vExpenses = vApp.workspace.value.data.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id }	// dépenses par nom
		vApp.edit { vApp.editor.reorderCategories(it, vExpenses.reversed()) }
		vApp.show(Screen.SETTINGS)
		vApp.openSettings(SettingsSection.CATEGORIES)
		fCompose.waitForIdle()
		fCompose.onNodeWithContentDescription("Trier par nom les dépenses").performScrollTo().performClick()
		fCompose.waitForIdle()
		assertEquals(vExpenses, vApp.workspace.value.data.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id })
	}
}
