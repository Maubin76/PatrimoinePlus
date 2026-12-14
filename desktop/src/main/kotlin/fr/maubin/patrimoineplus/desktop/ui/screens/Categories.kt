package fr.maubin.patrimoineplus.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.Panel
import fr.maubin.patrimoineplus.desktop.data.WorkspaceState
import fr.maubin.patrimoineplus.domain.calc.hasManualOrder
import fr.maubin.patrimoineplus.domain.calc.inDisplayOrder
import fr.maubin.patrimoineplus.domain.calc.sortedByName
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.components.GhostButton
import fr.maubin.patrimoineplus.ui.icons.CategoryIcons
import fr.maubin.patrimoineplus.ui.icons.LineIcons
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight

private val kBoxShape  = RoundedCornerShape(16.dp)									// boîte d'un groupe
private val kChipShape = RoundedCornerShape(8.dp)									// tuile d'une catégorie

/*
	Catégories de dépense et de revenu. Les dépenses sont rangées dans les
	cinq groupes du budget (les mêmes que les objectifs) : une boîte par
	groupe, une tuile par catégorie, dans l'ordre des noms ; glisser une tuile
	dans une autre boîte change son groupe (Budget.domains, comme le menu de
	la page Budget). Un clic sur une tuile ouvre la catégorie (nom, icône,
	groupe, suppression). Les revenus forment la dernière boîte, dans leur
	ordre (flèches). Section des réglages.
	inSpace      : données
	inController : contrôleur
*/
@Composable
fun CategoriesSection(
	inSpace      : WorkspaceState,
	inController : DesktopController
)
{
	val vBudget   by inController.budget.collectAsState()							// budget (groupes choisis)
	val vUsage    = inSpace.data.transactions.groupingBy { it.categoryId }.eachCount()	// opérations par catégorie
	val vExpenses = inSpace.data.categories.filter { it.kind == CategoryKind.EXPENSE }	// catégories de dépense
	val vBoxes    = remember { mutableStateMapOf<ExpenseTheme, Rect>() }				// place de chaque boîte, dans la fenêtre
	var vDragged  by remember { mutableStateOf<String?>(null) }						// catégorie glissée
	var vMove     by remember { mutableStateOf(Offset.Zero) }						// déplacement de la tuile glissée
	var vPointer  by remember { mutableStateOf(Offset.Zero) }						// pointeur, dans la fenêtre
	val vHover    = vDragged?.let { vBoxes.entries.firstOrNull { it.value.contains(vPointer) }?.key }	// boîte survolée
	val vFrom     = vExpenses.firstOrNull { it.id == vDragged }?.let { vBudget.themeOf(it.id, it.name) }	// groupe de la tuile glissée

	/*
		Tuile d'une catégorie de dépense, à glisser d'une boîte à l'autre.
		inCategory : catégorie
	*/
	@Composable
	fun DraggableChip(inCategory: Category)
	{
		var vOrigin by remember { mutableStateOf(Offset.Zero) }						// coin de la tuile, dans la fenêtre
		val vMine   = vDragged == inCategory.id											// tuile en cours de déplacement
		CategoryChip(
			inCategory = inCategory,
			inCount    = vUsage[inCategory.id] ?: 0,
			inLifted   = vMine,
			inModifier = Modifier
				.zIndex(if (vMine) 1f else 0f)
				.onGloballyPositioned { vOrigin = it.positionInRoot() }
				.graphicsLayer { if (vMine) { translationX = vMove.x; translationY = vMove.y } }
				.pointerInput(inCategory.id) {
					detectDragGestures(
						onDragStart  = { inAt -> vDragged = inCategory.id; vMove = Offset.Zero; vPointer = vOrigin + inAt },
						onDrag       = { inChange, inAmount -> inChange.consume(); vMove += inAmount; vPointer += inAmount },
						onDragEnd    = {
							val vTarget = vBoxes.entries.firstOrNull { it.value.contains(vPointer) }?.key	// boîte d'arrivée
							if (vTarget != null && vTarget != inController.budget.value.themeOf(inCategory.id, inCategory.name)) inController.setBudgetDomain(inCategory.id, vTarget)
							vDragged = null; vMove = Offset.Zero
						},
						onDragCancel = { vDragged = null; vMove = Offset.Zero }
					)
				},
			inOnClick  = { inController.openPanel(Panel.CategorySheet(inCategory.id)) }
		)
	}

	Text("Glissez une catégorie de dépense dans un autre groupe pour la ranger ailleurs : le budget, les objectifs du mois et le suivi utilisent ces groupes. Un clic sur une catégorie l’ouvre.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
	Spacer(Modifier.height(16.dp))
	BoxWithConstraints(Modifier.fillMaxWidth()) {
		val vColumns = if (maxWidth >= 900.dp) 3 else if (maxWidth >= 560.dp) 2 else 1	// boîtes par rangée
		val vWidth   = (maxWidth - 20.dp * (vColumns - 1)) / vColumns						// largeur d'une boîte
		val vCells   = ExpenseTheme.entries.map { it as ExpenseTheme? } + null				// cinq groupes, puis les revenus
		Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
			vCells.chunked(vColumns).forEach { inRow ->
				Row(Modifier.height(IntrinsicSize.Min).zIndex(if (vFrom != null && vFrom in inRow) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
					inRow.forEach { inTheme ->
						if (inTheme == null)
						{
							IncomeBox(inSpace, inController, vUsage, vWidth)
						}
						else
						{
							val vMembers = vExpenses.filter { vBudget.themeOf(it.id, it.name) == inTheme }.sortedByName { it.name }	// catégories du groupe, par nom
							GroupBox(
								inTitle    = inTheme.label,
								inCount    = vMembers.size,
								inWidth    = vWidth,
								inHover    = vHover == inTheme && vFrom != inTheme,
								inModifier = Modifier
									.zIndex(if (vFrom == inTheme) 1f else 0f)
									.onGloballyPositioned { vBoxes[inTheme] = it.boundsInRoot() }
									.semantics { contentDescription = "Groupe ${inTheme.label}" }
							) {
								if (vMembers.isEmpty()) Text("Glissez une catégorie ici", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
								vMembers.forEach { key(it.id) { DraggableChip(it) } }
							}
						}
					}
				}
			}
		}
	}
	Spacer(Modifier.height(16.dp))
	Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
		GhostButton(onClick = { inController.openPanel(Panel.CategorySheet(null, CategoryKind.EXPENSE)) }) { Text("Ajouter une catégorie de dépense") }
		GhostButton(onClick = { inController.openPanel(Panel.CategorySheet(null, CategoryKind.INCOME)) }) { Text("Ajouter une catégorie de revenu") }
		CategoryKind.entries.filter { inKind -> hasManualOrder(inSpace.data.categories.filter { it.kind == inKind }.map { it.sortOrder }) }.forEach { inKind ->
			val vWhat = if (inKind == CategoryKind.EXPENSE) "dépenses" else "revenus"				// nature, en clair
			GhostButton(onClick = { inController.sortCategoriesByName(inKind) }, modifier = Modifier.semantics { contentDescription = "Trier par nom les $vWhat" }) { Text("Trier par nom les $vWhat") }
		}
	}
}

/*
	Boîte d'un groupe : titre, nombre de catégories, tuiles ; aussi haute que
	ses voisines de rangée. Mise en avant quand une tuile glissée la survole.
	inTitle    : nom du groupe
	inCount    : nombre de catégories
	inWidth    : largeur
	inHover    : une tuile glissée la survole
	inModifier : place, repérage
	inContent  : tuiles
*/
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupBox(
	inTitle    : String,
	inCount    : Int,
	inWidth    : Dp,
	inHover    : Boolean,
	inModifier : Modifier = Modifier,
	inContent  : @Composable () -> Unit
)
{
	val vColors = MaterialTheme.colorScheme												// palette courante
	Column(
		inModifier
			.width(inWidth)
			.fillMaxHeight()
			.heightIn(min = 140.dp)
			.shadow(6.dp, kBoxShape, clip = false, ambientColor = vColors.onSurface.copy(alpha = 0.06f), spotColor = vColors.onSurface.copy(alpha = 0.10f))
			.background(if (inHover) vColors.surfaceContainerLow else vColors.surface, kBoxShape)
			.border(if (inHover) 2.dp else 1.dp, if (inHover) vColors.onSurface else vColors.onSurface.copy(alpha = 0.07f), kBoxShape)
			.padding(20.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(inTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
			Text("$inCount", style = MaterialTheme.typography.bodyMedium, color = vColors.onSurfaceVariant)
		}
		Spacer(Modifier.height(12.dp))
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { inContent() }
	}
}

/*
	Tuile d'une catégorie : icône, nom, nombre d'opérations ; soulevée
	pendant qu'on la glisse.
	inCategory : catégorie
	inCount    : nombre d'opérations
	inLifted   : tuile en cours de déplacement
	inModifier : place et geste de glisser
	inOnClick  : ouverture de la catégorie
*/
@Composable
private fun CategoryChip(
	inCategory : Category,
	inCount    : Int,
	inLifted   : Boolean,
	inModifier : Modifier,
	inOnClick  : () -> Unit
)
{
	val vColors = MaterialTheme.colorScheme												// palette courante
	Row(
		modifier          = inModifier
			.shadow(if (inLifted) 10.dp else 0.dp, kChipShape)
			.clip(kChipShape)
			.background(if (inLifted) vColors.surface else vColors.surfaceContainer)
			.clickable(onClickLabel = "Ouvrir la catégorie", onClick = inOnClick)
			.heightIn(min = 36.dp)
			.padding(horizontal = 12.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Icon(CategoryIcons.of(inCategory.icon), contentDescription = null, modifier = Modifier.size(16.dp))
		Spacer(Modifier.width(8.dp))
		Text(inCategory.name + if (inCategory.archived) " (archivée)" else "", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (inCategory.archived) vColors.onSurfaceVariant else vColors.onSurface)
		Spacer(Modifier.width(8.dp))
		Text("$inCount", style = MaterialTheme.typography.bodySmall, color = vColors.onSurfaceVariant)
	}
}

/*
	Boîte des revenus : catégories dans leur ordre d'affichage, flèches pour
	les réordonner, clic pour ouvrir.
	inSpace      : données
	inController : contrôleur
	inUsage      : opérations par catégorie
	inWidth      : largeur
*/
@Composable
private fun IncomeBox(
	inSpace      : WorkspaceState,
	inController : DesktopController,
	inUsage      : Map<String?, Int>,
	inWidth      : Dp
)
{
	val vList = inSpace.data.categories.filter { it.kind == CategoryKind.INCOME }.inDisplayOrder()	// revenus, dans leur ordre
	GroupBox(inTitle = "Revenus", inCount = vList.size, inWidth = inWidth, inHover = false) {
		Column(Modifier.fillMaxWidth()) {
			vList.forEachIndexed { inIndex, inCategory ->
				if (inIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
				Row(
					modifier          = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClickLabel = "Ouvrir la catégorie") { inController.openPanel(Panel.CategorySheet(inCategory.id)) },
					verticalAlignment = Alignment.CenterVertically
				) {
					Icon(CategoryIcons.of(inCategory.icon), contentDescription = null, modifier = Modifier.size(16.dp))
					Spacer(Modifier.width(8.dp))
					Text(inCategory.name + if (inCategory.archived) " (archivée)" else "", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
					Text("${inUsage[inCategory.id] ?: 0}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					IconButton(onClick = { move(inController, vList.map { it.id }, inIndex, -1) }, enabled = inIndex > 0) {
						Icon(LineIcons.ChevronUp, contentDescription = "Monter ${inCategory.name}", modifier = Modifier.size(16.dp))
					}
					IconButton(onClick = { move(inController, vList.map { it.id }, inIndex, 1) }, enabled = inIndex < vList.lastIndex) {
						Icon(LineIcons.ChevronDown, contentDescription = "Descendre ${inCategory.name}", modifier = Modifier.size(16.dp))
					}
				}
			}
		}
	}
}

/*
	Déplace une catégorie d'un rang dans l'ordre de sa nature.
	inController : contrôleur
	inIds        : ordre actuel
	inIndex      : rang de la catégorie
	inStep       : -1 pour monter, +1 pour descendre
*/
private fun move(
	inController : DesktopController,
	inIds        : List<String>,
	inIndex      : Int,
	inStep       : Int
)
{
	val vIds = inIds.toMutableList()											// nouvel ordre
	java.util.Collections.swap(vIds, inIndex, inIndex + inStep)
	inController.edit { inController.editor.reorderCategories(it, vIds) }
}
