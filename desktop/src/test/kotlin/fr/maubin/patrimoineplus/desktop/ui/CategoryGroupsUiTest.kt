package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.desktop.SettingsSection
import fr.maubin.patrimoineplus.desktop.data.DesktopConfig
import fr.maubin.patrimoineplus.desktop.data.Workspace
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import fr.maubin.patrimoineplus.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/*
	Groupes des catégories dans les réglages du PC (Réglages › Catégories) :
	une boîte par groupe du budget, une tuile par catégorie de dépense ;
	tuile glissée dans une autre boîte, groupe choisi dans le panneau de la
	catégorie puis rendu à celui de son nom ; capture
	build/captures-brume/categories-groupes.png.
*/
class CategoryGroupsUiTest
{
	@get:Rule
	val fCompose = createComposeRule()											// interface testée

	@get:Rule
	val fTemp = TemporaryFolder()													// réglages jetables

	private val kClock = Clock.fixed(Instant.parse("2026-10-12T09:00:00Z"), ZoneId.of("Europe/Paris"))	// horloge figée

	/*
		Contrôleur en démonstration, en clair, sur Réglages › Catégories.
	*/
	private fun demo(): DesktopController =
		DesktopController(DesktopConfig(fTemp.root.toPath().resolve("desktop.properties")), Workspace(kClock), null, kClock).apply {
			openDemo(); setAppearance(ThemeMode.LIGHT); show(Screen.SETTINGS); openSettings(SettingsSection.CATEGORIES)
		}

	/*
		Les cinq groupes et les revenus en boîtes, chaque catégorie de dépense
		dans celle de son groupe (tiré de son nom) ; capture pour relecture.
	*/
	@Test
	fun groupsAsBoxes()
	{
		val vApp   = demo()																// démonstration
		val vScene = ImageComposeScene(width = 1440, height = 1000, density = Density(1f)) { App(vApp) { null } }	// scène hors écran
		vScene.render()
		File("build/captures-brume").mkdirs()
		File("build/captures-brume/categories-groupes.png").writeBytes(vScene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		vScene.close()
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		ExpenseTheme.entries.forEach { fCompose.onNodeWithContentDescription("Groupe ${it.label}").assertExists() }
		fCompose.onNodeWithText("Revenus").assertExists()
		vApp.workspace.value.data.categories.filter { it.kind == CategoryKind.EXPENSE && !it.archived }.forEach { inCategory ->
			fCompose.onNode(hasText(inCategory.name) and hasClickAction() and hasAnyAncestor(androidx.compose.ui.test.hasContentDescription("Groupe ${themeOfCategory(inCategory.name).label}"))).assertExists()
		}
	}

	/*
		Une tuile glissée dans la boîte d'un autre groupe y range la
		catégorie (budget, donc objectifs et suivi) et y apparaît.
	*/
	@Test
	fun dragIntoAnotherGroup()
	{
		val vApp     = demo()															// démonstration
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		val vShop    = vApp.workspace.value.data.categories.single { it.name == "Shopping" }	// catégorie glissée
		val vTarget  = if (themeOfCategory(vShop.name) == ExpenseTheme.LIVING) ExpenseTheme.MISC else ExpenseTheme.LIVING	// autre groupe
		val vChip    = fCompose.onNode(hasText("Shopping") and hasClickAction()).performScrollTo()	// tuile
		val vFrom    = vChip.fetchSemanticsNode().boundsInRoot.center									// centre de la tuile
		val vTo      = fCompose.onNodeWithContentDescription("Groupe ${vTarget.label}").fetchSemanticsNode().boundsInRoot.center	// centre de la boîte
		vChip.performTouchInput { swipe(center, center + Offset(vTo.x - vFrom.x, vTo.y - vFrom.y), 400L) }
		fCompose.waitForIdle()
		assertEquals(vTarget, vApp.budget.value.themeOf(vShop.id, vShop.name))
		assertEquals(vTarget, vApp.budget.value.domains[vShop.id])
		fCompose.onNode(hasText("Shopping") and hasClickAction() and hasAnyAncestor(androidx.compose.ui.test.hasContentDescription("Groupe ${vTarget.label}"))).assertExists()
	}

	/*
		Clic sur une tuile : le panneau de la catégorie propose son groupe ;
		« Plaisirs » choisi puis enregistré ; puis « D'après son nom » retire
		le choix.
	*/
	@Test
	fun groupFromPanel()
	{
		val vApp  = demo()																// démonstration
		fCompose.setContent { App(vApp) { null } }
		fCompose.waitForIdle()
		val vFood = vApp.workspace.value.data.categories.single { it.name == "Alimentation" }	// catégorie modifiée
		fCompose.onNode(hasText("Alimentation") and hasClickAction()).performScrollTo().performClick()
		fCompose.onNodeWithText("Groupe du budget").performClick()
		fCompose.onNode(hasText("Plaisirs") and hasAnyAncestor(isPopup())).performClick()
		fCompose.onNodeWithText("Enregistrer").performClick()
		fCompose.waitForIdle()
		assertEquals(ExpenseTheme.PLEASURE, vApp.budget.value.domains[vFood.id])
		fCompose.onNode(hasText("Alimentation") and hasClickAction()).performScrollTo().performClick()
		fCompose.onNodeWithText("Groupe du budget").performClick()
		fCompose.onNode(hasText("D’après son nom (Vie courante)") and hasAnyAncestor(isPopup())).performClick()
		fCompose.onNodeWithText("Enregistrer").performClick()
		fCompose.waitForIdle()
		assertFalse(vFood.id in vApp.budget.value.domains)
	}
}
