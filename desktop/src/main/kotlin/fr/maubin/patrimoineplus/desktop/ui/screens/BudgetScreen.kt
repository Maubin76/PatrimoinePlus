package fr.maubin.patrimoineplus.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.data.WorkspaceState
import fr.maubin.patrimoineplus.desktop.ui.components.CellField
import fr.maubin.patrimoineplus.desktop.ui.components.Cell
import fr.maubin.patrimoineplus.desktop.ui.components.Hint
import fr.maubin.patrimoineplus.desktop.ui.components.MenuCell
import fr.maubin.patrimoineplus.desktop.ui.components.SankeyDiagram
import fr.maubin.patrimoineplus.desktop.ui.components.TileRow
import fr.maubin.patrimoineplus.domain.format.editableEuros
import fr.maubin.patrimoineplus.domain.format.parseEuros
import fr.maubin.patrimoineplus.ui.budget.Budget
import fr.maubin.patrimoineplus.ui.budget.BudgetLine
import fr.maubin.patrimoineplus.ui.budget.BudgetLineView
import fr.maubin.patrimoineplus.ui.budget.BudgetSection
import fr.maubin.patrimoineplus.ui.budget.BudgetView
import fr.maubin.patrimoineplus.ui.budget.cashFlow
import fr.maubin.patrimoineplus.ui.budget.compareBudget
import fr.maubin.patrimoineplus.ui.components.AmountText
import fr.maubin.patrimoineplus.ui.components.MonthSwitcher
import fr.maubin.patrimoineplus.ui.components.Tile
import fr.maubin.patrimoineplus.ui.components.TileFigure
import fr.maubin.patrimoineplus.ui.components.monthTitle
import fr.maubin.patrimoineplus.ui.icons.LineIcons
import java.time.YearMonth
import java.util.UUID
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.ThemeView
import fr.maubin.patrimoineplus.ui.components.flowAccent
import fr.maubin.patrimoineplus.ui.components.FlowAccent
import fr.maubin.patrimoineplus.ui.components.isColorful
import androidx.compose.ui.graphics.Color
import fr.maubin.patrimoineplus.desktop.Screen
import fr.maubin.patrimoineplus.domain.format.formatFrenchDate
import java.time.LocalDate
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import fr.maubin.patrimoineplus.domain.format.kCurrencySeparator
import fr.maubin.patrimoineplus.ui.components.heroFilled
import fr.maubin.patrimoineplus.desktop.ui.tour.tourAnchor
import fr.maubin.patrimoineplus.desktop.ui.AssistantHint
import fr.maubin.patrimoineplus.desktop.ui.LocalAssistantRoom
import fr.maubin.patrimoineplus.data.DataSet
import fr.maubin.patrimoineplus.ui.budget.investmentMember
import fr.maubin.patrimoineplus.ui.budget.investmentMembers
import fr.maubin.patrimoineplus.domain.model.Profile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import fr.maubin.patrimoineplus.desktop.ui.LocalSavePicker
import fr.maubin.patrimoineplus.desktop.ui.components.exportSankeyPng
import fr.maubin.patrimoineplus.desktop.ui.components.SankeyExportDialog
import fr.maubin.patrimoineplus.desktop.ui.components.SankeyStyle
import fr.maubin.patrimoineplus.ui.theme.isDark
import fr.maubin.patrimoineplus.desktop.ui.components.PageHeader
import fr.maubin.patrimoineplus.ui.components.LemonButton
import fr.maubin.patrimoineplus.ui.components.GhostPill
import fr.maubin.patrimoineplus.ui.components.LemonPillButton
import fr.maubin.patrimoineplus.ui.components.GhostButton
import fr.maubin.patrimoineplus.ui.budget.budgetScope
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import fr.maubin.patrimoineplus.domain.calc.sortedByName
import fr.maubin.patrimoineplus.domain.calc.kNameOrder
import androidx.compose.runtime.key
import fr.maubin.patrimoineplus.ui.budget.missingSuggestions
import fr.maubin.patrimoineplus.ui.budget.kCapitalCategory
import fr.maubin.patrimoineplus.ui.budget.kRepaidCapital

private const val kNameWeight   = 2.4f											// largeur relative de la colonne du nom
private const val kExportHeading = "Budget prévisionnel : cashflow mensuel"		// titre de l'image exportée
private const val kAmountWeight = 1.2f											// largeur relative de la colonne du montant

/*
	Budget prévisionnel, page de planification d'un mois type qui
	s'applique à chaque mois : lignes libres d'entrées, de dépenses (rangées
	par domaine) et d'investissements, chiffres clés et diagramme de
	cashflow ; comptes suivis (réel du budget et des objectifs du mois,
	tirés automatiquement du budget) et domaine de chaque catégorie de
	dépense. Le budget, commun à toute la famille, est enregistré dans le
	fichier d'échange à chaque modification.
	inSpace      : données de la vue (date du jour)
	inController : contrôleur
	inFamily     : données de toute la famille (réel comparé au budget)
*/
@Composable
fun BudgetScreen(
	inSpace      : WorkspaceState,
	inController : DesktopController,
	inFamily     : DataSet = inSpace.data
)
{
	val vBudget  by inController.budget.collectAsState()								// budget
	val vView    = remember(vBudget, inFamily) { compareBudget(vBudget, inFamily, YearMonth.from(inSpace.today)) }	// budget rangé par thème
	val vMembers = remember(vBudget, inFamily) { investmentMembers(vBudget, inFamily.accounts, inFamily.profiles) }	// membre de chaque investissement (famille à plusieurs profils)
	val vDiagram = remember(vView, vMembers) { cashFlow(vView, false, vMembers) }		// diagramme du budget
	val vUpdate  = { inLines: List<BudgetLine> -> inController.setBudgetLines(inLines) }	// enregistre les lignes (domaines et comptes suivis gardés)
	val vPick    = LocalSavePicker.current													// choix du fichier de l'image
	val vSet     by inController.settings.collectAsState()									// réglages (apparence proposée pour l'image)
	val vDark    = vSet.appearance.isDark()													// mode sombre effectif
	var vExport  by remember { mutableStateOf(false) }										// prévisualisation de l'export ouverte
	Column(
		modifier            = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp).padding(top = 6.dp, bottom = 28.dp).padding(bottom = LocalAssistantRoom.current),
		verticalArrangement = Arrangement.spacedBy(20.dp)
	) {
		PageHeader(
			inTitle    = "Budget prévisionnel",
			inSubtitle = if (inFamily.profiles.size > 1) "Commun à toute la famille" else null,
			inPrimary = { LemonButton("Nouvelle opération", inController::newOperation, inIcon = LineIcons.Plus) }
		)
		Box(Modifier.tourAnchor("budget.figures")) { Figures(vBudget) }
		Box(Modifier.tourAnchor("budget.accounts")) { ScopeTile(vBudget, inFamily, inController) }
		Tile(
			inTitle    = "Cashflow",
			inModifier = Modifier.tourAnchor("budget.cashflow"),
			inAction   = {
				TextButton(onClick = { vExport = true }, enabled = vDiagram.total > 0L) { Text("Exporter") }
			}
		) {
			if (vDiagram.total <= 0L)
			{
				AssistantHint("Ajoutez des entrées et des dépenses ci-dessous pour voir le schéma.")
			}
			else
			{
				SankeyDiagram(vDiagram, "Budget")
				if (vDiagram.deficit) Hint("Les sorties dépassent les entrées : le déficit apparaît comme une entrée, à gauche.")
			}
		}
		Box(Modifier.tourAnchor("budget.lines")) {
			TileRow(
				Cell(1f) { inMod -> SectionTile(BudgetSection.INCOME, vView, vBudget, vUpdate, inMod) },
				Cell(1f) { inMod -> SectionTile(BudgetSection.INVESTMENT, vView, vBudget, vUpdate, inMod, inFamily) },
				inMinWidth = 760.dp
			)																				// entrées et investissements côte à côte
		}
		Box(Modifier.tourAnchor("budget.groups")) { ExpenseTile(vBudget, inFamily, inController) }
	}
	if (vExport)
	{
		SankeyExportDialog(
			inDiagram     = vDiagram,
			inCenterTitle = "Budget",
			inHeading     = kExportHeading,
			inStart       = SankeyStyle(vDark, vSet.colors, vSet.glass, inFamily.themes.firstOrNull { it.id == vSet.palette }, vSet.hidden),
			inThemes      = inFamily.themes,
			inOnExport    = { inStyle ->
				vPick("cashflow-budget-${YearMonth.from(inSpace.today)}.png")?.let { inPath ->
					vExport = false
					inController.showNotice(exportSankeyPng(vDiagram, "Budget", kExportHeading, inStyle, inPath)?.let { "Export impossible : $it" } ?: "Image enregistrée : $inPath")
				}
			},
			inOnDismiss   = { vExport = false }
		)
	}
}

/*
	Chiffres clés du budget : entrées, dépenses, investissements, reste.
	inBudget : budget
*/
@Composable
private fun Figures(inBudget: Budget)
{
	TileRow(
		*BudgetSection.entries.map { inSection ->
			Cell(1f) { inMod ->
				Tile(inModifier = inMod, inAccent = sectionAccent(inSection)) {
					TileFigure(inSection.label) { AmountText(inCents = inBudget.total(inSection), inStyle = MaterialTheme.typography.headlineSmall) }
				}
			}
		}.toTypedArray(),
		Cell(1.6f) { inMod ->
			Tile(inModifier = inMod, inFilled = heroFilled()) {
				TileFigure("Reste") { AmountText(inCents = inBudget.remaining, inStyle = MaterialTheme.typography.headlineLarge, inShowPlusSign = true, inTrend = true) }
			}
		},
		inMinWidth = 1000.dp
	)
}

/*
	Tuile d'une rubrique : ses lignes (nom et montant) ; « + » ajoute une
	ligne. Entrées et investissements : « + » sur la ligne du titre. Dépenses :
	les six thèmes toujours affichés, sur deux colonnes de trois, chacun avec
	son total et son « + », qui range la nouvelle ligne dans ce thème.
	inSection  : rubrique
	inView     : budget rangé par thème
	inBudget   : budget
	inUpdate   : enregistre les lignes
	inModifier : place de la tuile
	inFamily   : données de la famille (investissements rangés par membre dès deux profils)
*/
@Composable
private fun SectionTile(
	inSection  : BudgetSection,
	inView     : BudgetView,
	inBudget   : Budget,
	inUpdate   : (List<BudgetLine>) -> Unit,
	inModifier : Modifier = Modifier,
	inFamily   : DataSet? = null
)
{
	val vProfiles = inFamily?.profiles.orEmpty().sortedByName { it.name }.takeIf { it.size > 1 && inSection == BudgetSection.INVESTMENT }	// membres, par nom : investissements rangés par membre
	val vChange = { inLineView: BudgetLineView -> { inNew: BudgetLine? -> inUpdate(inBudget.lines.mapNotNull { if (it.id == inLineView.line.id) inNew else it }) } }	// modification d'une ligne
	val vAdd    = { inTheme: ExpenseTheme?, inMember: String? -> inUpdate(inBudget.lines + BudgetLine(UUID.randomUUID().toString(), inSection, "", 0, theme = inTheme, profileId = inMember)) }	// ajout d'une ligne
	Tile(
		inModifier   = inModifier,
		inTitle      = inSection.label,
		inTitleStyle = MaterialTheme.typography.headlineSmall,							// titre de rubrique, bien visible
		inAccent     = sectionAccent(inSection),
		inAction     = {
			Text("Total ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			AmountText(inCents = inBudget.total(inSection), inStyle = MaterialTheme.typography.titleMedium)
			if (vProfiles == null) AddButton("Ajouter une ligne aux ${inSection.label.lowercase()}") { vAdd(null, null) }
		}
	) {
		if (vProfiles != null)
		{
			val vLines = inView.section(inSection)											// investissements
			val vOf    = { inLine: BudgetLineView -> investmentMember(inLine.line, inFamily!!.accounts, inFamily.profiles) }	// membre d'une ligne (premier profil : dans l'ordre des profils, pas par nom)
			vProfiles.forEach { inProfile ->
				val vMine = vLines.filter { vOf(it) == inProfile.id }							// investissements du membre
				GroupRow(inProfile.name, vMine.sumOf { it.line.amount }, inMenu = true) { vAdd(null, inProfile.id) }
				byName(vMine).forEach { inLineView -> key(inLineView.line.id) { LineRow(inLineView, vChange(inLineView), vProfiles.filter { it.id != inProfile.id }) } }
			}
		}
		else
		{
			val vLines = inView.section(inSection)											// lignes de la rubrique
			if (vLines.isEmpty()) Hint(if (inSection == BudgetSection.INCOME) "Salaire, primes, loyers perçus…" else "Versements vers un livret, un PEA, une assurance vie…")
			byName(vLines).forEach { inLineView -> key(inLineView.line.id) { LineRow(inLineView, vChange(inLineView)) } }
		}
	}
}

/*
	Lignes du budget par nom ; une ligne sans nom (qui vient d'être ajoutée)
	reste en bas, à sa place de saisie.
	inLines : lignes
*/
private fun byName(inLines: List<BudgetLineView>): List<BudgetLineView> =
	inLines.sortedWith(compareBy<BudgetLineView> { it.line.name.isBlank() }.then(compareBy(kNameOrder) { it.line.name }))

/*
	Bouton « + » d'ajout d'une ligne, aligné sur la colonne des « × ».
	inDescription : action lue par les lecteurs d'écran
	inOnClick     : ajout
*/
@Composable
private fun AddButton(
	inDescription : String,
	inOnClick     : () -> Unit
)
{
	Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
		IconButton(onClick = inOnClick, modifier = Modifier.semantics { contentDescription = inDescription }) {
			Icon(LineIcons.Plus, contentDescription = null, modifier = Modifier.size(20.dp))
		}
	}
}

/*
	Ligne d'un groupe (thème de dépenses, ou membre de la famille pour les
	investissements) : nom, total de ses lignes et « + » qui ajoute une
	ligne dans ce groupe.
	inLabel   : nom du groupe
	inPlanned : total des lignes du groupe
	inMenu    : lignes avec un menu (membre) : total aligné sur leurs montants
	inOnAdd   : ajout d'une ligne au groupe
*/
@Composable
private fun GroupRow(
	inLabel   : String,
	inPlanned : Long,
	inMenu    : Boolean = false,
	inOnAdd   : () -> Unit
)
{
	Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
		val vStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp)	// sous-titre : entre le texte des lignes et le titre de rubrique
		Text(inLabel, style = vStyle, modifier = Modifier.weight(kNameWeight).padding(end = 12.dp))
		Box(Modifier.weight(kAmountWeight).padding(end = 12.dp), contentAlignment = Alignment.CenterEnd) { AmountText(inCents = inPlanned, inStyle = vStyle) }
		if (inMenu) Spacer(Modifier.width(40.dp))
		AddButton("Ajouter une ligne à $inLabel", inOnAdd)
	}
	HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))	// trait sous le thème, plus marqué qu'un filet
}

/*
	Ligne de budget modifiable : nom et montant, sans filets ; « × » la
	retire. Une dépense reste dans le thème où elle a été ajoutée ; un
	investissement change de membre par son menu (icône famille).
	inView     : ligne
	inOnChange : nouvelle ligne ; null pour la retirer
	inMoveTo   : autres membres où déplacer la ligne ; vide sans menu
*/
@Composable
private fun LineRow(
	inView     : BudgetLineView,
	inOnChange : (BudgetLine?) -> Unit,
	inMoveTo   : List<Profile> = emptyList()
)
{
	val vLine   = inView.line																// ligne
	var vAmount by remember(vLine.id) { mutableStateOf(if (vLine.amount == 0L) "" else editableEuros(vLine.amount)) }	// montant tapé
	Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
		CellField(vLine.name, { inOnChange(vLine.copy(name = it)) }, Modifier.weight(kNameWeight).padding(end = 12.dp), inPlaceholder = "Nom", inUnderline = false)
		Row(Modifier.weight(kAmountWeight).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			CellField(
				inValue     = vAmount,
				inOnChange  = { inText -> vAmount = inText; (if (inText.isBlank()) 0L else parseEuros(inText)?.takeIf { it >= 0 })?.let { inOnChange(vLine.copy(amount = it)) } },
				inModifier  = Modifier.weight(1f),
				inPlaceholder = "0,00",
				inEnd       = true,
				inError     = vAmount.isNotBlank() && parseEuros(vAmount)?.let { it >= 0 } != true,
				inUnderline = false
			)
			Text("$kCurrencySeparator€", style = MaterialTheme.typography.bodyLarge)						// même fin que les totaux : chiffres alignés
		}
		if (inMoveTo.isNotEmpty())
		{
			var vMenu by remember { mutableStateOf(false) }									// menu des membres ouvert
			Box(Modifier.width(40.dp)) {
				IconButton(onClick = { vMenu = true }) { Icon(LineIcons.Family, contentDescription = "Changer de membre", modifier = Modifier.size(18.dp)) }
				DropdownMenu(expanded = vMenu, onDismissRequest = { vMenu = false }) {
					inMoveTo.forEach { inProfile ->
						DropdownMenuItem(text = { Text("Passer à ${inProfile.name}") }, onClick = { vMenu = false; inOnChange(vLine.copy(profileId = inProfile.id)) })
					}
				}
			}
		}
		Box(Modifier.width(40.dp)) {
			IconButton(onClick = { inOnChange(null) }) { Icon(LineIcons.Close, contentDescription = "Retirer la ligne", modifier = Modifier.size(16.dp)) }
		}
	}
}

/*
	Couleur d'une rubrique du budget dans le thème Coloré : entrées
	menthe, dépenses corail, investissements ambre.
	inSection : rubrique
*/
@Composable
private fun sectionAccent(inSection: BudgetSection): Color =
	flowAccent(
		when (inSection)
		{
			BudgetSection.INCOME     -> FlowAccent.INFLOW
			BudgetSection.EXPENSE    -> FlowAccent.OUTFLOW
			BudgetSection.INVESTMENT -> FlowAccent.INVEST
		}
	)

/*
	Comptes suivis par le budget : le réel du budget et des objectifs du
	mois vient de ces comptes, comptés en entier quelle que soit la vue. Une
	pastille par compte courant (choisie : pleine) ; par défaut, les comptes
	courants joints ; « Par défaut » revient à ce choix. Les objectifs du
	mois sont tirés tout seuls du budget : un lien mène à leur suivi.
	inBudget     : budget
	inFamily     : données de toute la famille
	inController : contrôleur
*/
@Composable
private fun ScopeTile(
	inBudget     : Budget,
	inFamily     : DataSet,
	inController : DesktopController
)
{
	val vScope    = budgetScope(inBudget, inFamily.accounts)								// comptes suivis
	val vAccounts = inFamily.accounts.filter { (it.type == AccountType.CHECKING && !it.archived) || it.id in vScope.accounts.orEmpty() }.sortedBy { it.sortOrder }	// comptes proposés
	val vToggle   = { inId: String ->
		val vNow  = vScope.accounts.orEmpty()												// comptes suivis
		val vNext = if (inId in vNow) vNow - inId else vNow + inId							// comptes après le clic
		inController.setBudgetAccounts(vAccounts.map { it.id }.filter { it in vNext })
	}																					// ajoute ou retire un compte
	Tile(
		inTitle  = "Comptes suivis",
		inAction = {
			if (vScope.chosen) TextButton(onClick = { inController.setBudgetAccounts(emptyList()) }) { Text("Par défaut") }
			TextButton(onClick = { inController.show(Screen.GOALS) }) { Text("Voir les objectifs du mois") }
		}
	) {
		Text(
			when
			{
				vScope.chosen           -> "Le réel du budget et les objectifs du mois, tirés tout seuls de ce budget, viennent des comptes choisis, comptés en entier quelle que soit la vue."
				vScope.accounts != null -> "Par défaut, les comptes courants joints. Le réel du budget et les objectifs du mois, tirés tout seuls de ce budget, en viennent, comptés en entier quelle que soit la vue."
				else                    -> "Aucun compte joint : tous les comptes sont suivis. Choisissez les comptes du budget du foyer ; les objectifs du mois, tirés tout seuls de ce budget, en viendront."
			},
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)
		Spacer(Modifier.height(12.dp))
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			vAccounts.forEach { inAccount ->
				val vOn = vScope.accounts?.contains(inAccount.id) == true					// compte suivi
				GhostPill(
					inLabel    = inAccount.name,
					inOnClick  = { vToggle(inAccount.id) },
					inModifier = Modifier.semantics { contentDescription = (if (vOn) "Ne plus suivre " else "Suivre ") + inAccount.name },
					inIcon     = if (vOn) LineIcons.Check else null,
					inSelected = vOn
				)
			}
		}
	}
}

/*
	Dépenses du budget : une ligne par catégorie de dépense (le montant prévu
	chaque mois), rangées par groupe (Charges fixes, Vie courante, Plaisirs,
	Projets et occasions, Imprévus / Divers ; les investissements forment le
	sixième groupe, dans leur tuile), par nom dans chaque groupe. Le menu
	d'une catégorie change son groupe ; le capital des crédits a sa ligne
	dans les charges fixes ; les anciennes dépenses libres restent « à
	rattacher » à une catégorie. « Ajouter les catégories conseillées » crée
	celles qui manquent.
	inBudget     : budget
	inFamily     : données de toute la famille (catégories, crédits)
	inController : contrôleur
*/
@Composable
private fun ExpenseTile(
	inBudget     : Budget,
	inFamily     : DataSet,
	inController : DesktopController
)
{
	val vExpenses = inFamily.categories.filter { it.kind == CategoryKind.EXPENSE && (!it.archived || inBudget.plannedFor(it.id) > 0L) }	// catégories proposées
	val vNames    = inFamily.categories.associate { it.id to it.name }						// noms des catégories
	val vMissing  = missingSuggestions(inFamily.categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.name })	// catégories conseillées absentes
	val vLegacy   = inBudget.lines.filter { it.section == BudgetSection.EXPENSE && (it.categoryId == null || (it.categoryId != kCapitalCategory && it.categoryId !in vNames)) }	// dépenses libres à rattacher
	val vCapital  = inFamily.loans.isNotEmpty() || inBudget.plannedFor(kCapitalCategory) > 0L	// ligne du capital des crédits
	Tile(
		inTitle      = BudgetSection.EXPENSE.label,
		inTitleStyle = MaterialTheme.typography.headlineSmall,
		inAccent     = sectionAccent(BudgetSection.EXPENSE),
		inAction     = {
			if (vMissing.isNotEmpty()) TextButton(onClick = inController::addSuggestedCategories) { Text("Ajouter les catégories conseillées") }
			Text("Total ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			AmountText(inCents = inBudget.total(BudgetSection.EXPENSE), inStyle = MaterialTheme.typography.titleMedium)
		}
	) {
		Text("Une ligne par catégorie de dépense : le montant prévu chaque mois, le même que celui suivi dans les objectifs. Le menu d’une catégorie change son groupe.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Top) {
			listOf(listOf(ExpenseTheme.FIXED, ExpenseTheme.LIVING, ExpenseTheme.PLEASURE), listOf(ExpenseTheme.PROJECTS, ExpenseTheme.MISC)).forEach { inColumn ->
				Column(Modifier.weight(1f)) {
					inColumn.forEach { inTheme ->
						val vCategories = vExpenses.filter { inBudget.themeOf(it.id, it.name) == inTheme }.sortedByName { it.name }	// catégories du groupe
						val vOld        = vLegacy.filter { (it.theme ?: ExpenseTheme.MISC) == inTheme }	// lignes libres du groupe
						val vTotal      = vCategories.sumOf { inBudget.plannedFor(it.id) } + vOld.sumOf { it.amount } + if (inTheme == ExpenseTheme.FIXED) inBudget.plannedFor(kCapitalCategory) else 0L	// total prévu
						GroupHeader(inTheme.label, vTotal)
						if (vCategories.isEmpty() && vOld.isEmpty() && !(inTheme == ExpenseTheme.FIXED && vCapital)) Hint("Aucune catégorie dans ce groupe.")
						vCategories.forEach { inCategory ->
							key(inCategory.id) { CategoryRow(inCategory.id, inCategory.name, inBudget, inController) }
						}
						if (inTheme == ExpenseTheme.FIXED && vCapital) key(kCapitalCategory) { CategoryRow(kCapitalCategory, kRepaidCapital, inBudget, inController) }
						vOld.forEach { inLine -> key(inLine.id) { LegacyRow(inLine, vExpenses.sortedByName { it.name }, inBudget, inController) } }
					}
				}
			}
		}
	}
}

/*
	En-tête d'un groupe de dépenses : nom et total prévu, trait dessous.
	inLabel   : nom du groupe
	inPlanned : total prévu du groupe
*/
@Composable
private fun GroupHeader(
	inLabel   : String,
	inPlanned : Long
)
{
	Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
		val vStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp)	// sous-titre : entre le texte des lignes et le titre de rubrique
		Text(inLabel, style = vStyle, modifier = Modifier.weight(kNameWeight).padding(end = 12.dp))
		Box(Modifier.weight(kAmountWeight).padding(end = 12.dp), contentAlignment = Alignment.CenterEnd) { AmountText(inCents = inPlanned, inStyle = vStyle) }
		Spacer(Modifier.width(40.dp))
	}
	HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))	// trait sous le groupe, plus marqué qu'un filet
}

/*
	Ligne d'une catégorie de dépense : son nom, son montant prévu (vide = 0)
	et un menu pour changer son groupe (« choisi » quand il diffère de celui
	que suggère son nom) ; le capital des crédits n'a pas de menu.
	inId         : catégorie, ou kCapitalCategory
	inName       : nom affiché
	inBudget     : budget
	inController : contrôleur
*/
@Composable
private fun CategoryRow(
	inId         : String,
	inName       : String,
	inBudget     : Budget,
	inController : DesktopController
)
{
	val vPlanned = inBudget.plannedFor(inId)												// montant prévu
	var vAmount  by remember(inId) { mutableStateOf(if (vPlanned == 0L) "" else editableEuros(vPlanned)) }	// montant tapé
	var vMenu    by remember { mutableStateOf(false) }										// menu des groupes ouvert
	val vChosen  = inId in inBudget.domains												// groupe choisi (et non tiré du nom)
	Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
		Row(Modifier.weight(kNameWeight).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			Text(inName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
			if (vChosen) Text("  choisi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
		Row(Modifier.weight(kAmountWeight).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			CellField(
				inValue       = vAmount,
				inOnChange    = { inText -> vAmount = inText; (if (inText.isBlank()) 0L else parseEuros(inText)?.takeIf { it >= 0 })?.let { inController.setPlanned(inId, inName, it) } },
				inModifier    = Modifier.weight(1f).semantics { contentDescription = "Prévu pour $inName" },
				inPlaceholder = "0,00",
				inEnd         = true,
				inError       = vAmount.isNotBlank() && parseEuros(vAmount)?.let { it >= 0 } != true,
				inUnderline   = false
			)
			Text("$kCurrencySeparator€", style = MaterialTheme.typography.bodyLarge)
		}
		Box(Modifier.width(40.dp)) {
			if (inId != kCapitalCategory)
			{
				IconButton(onClick = { vMenu = true }, modifier = Modifier.semantics { contentDescription = "Groupe de $inName" }) { Icon(LineIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(16.dp)) }
				DropdownMenu(expanded = vMenu, onDismissRequest = { vMenu = false }) {
					val vTheme = inBudget.themeOf(inId, inName)										// groupe actuel
					ExpenseTheme.entries.forEach { inTheme ->
						DropdownMenuItem(
							text        = { Text(inTheme.label) },
							onClick     = { vMenu = false; inController.setBudgetDomain(inId, inTheme) },
							leadingIcon = { if (inTheme == vTheme) Icon(LineIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) else Spacer(Modifier.size(16.dp)) }
						)
					}
					if (vChosen)
					{
						HorizontalDivider()
						DropdownMenuItem(text = { Text("D’après son nom (${themeOfCategory(inName).label})") }, onClick = { vMenu = false; inController.setBudgetDomain(inId, null) })
					}
				}
			}
		}
	}
}

/*
	Ancienne dépense libre, pas encore rattachée : son nom, son montant, « à
	rattacher », un menu des catégories pour la rattacher et « × » pour la
	retirer.
	inLine       : ligne libre
	inCategories : catégories de dépense proposées, par nom
	inBudget     : budget
	inController : contrôleur
*/
@Composable
private fun LegacyRow(
	inLine       : BudgetLine,
	inCategories : List<fr.maubin.patrimoineplus.domain.model.Category>,
	inBudget     : Budget,
	inController : DesktopController
)
{
	var vMenu by remember { mutableStateOf(false) }										// menu des catégories ouvert
	Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
		Column(Modifier.weight(kNameWeight).padding(end = 12.dp)) {
			Text(inLine.name.ifBlank { "Ligne sans nom" }, style = MaterialTheme.typography.bodyLarge)
			Text("à rattacher à une catégorie", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
		}
		Box(Modifier.weight(kAmountWeight).padding(end = 12.dp), contentAlignment = Alignment.CenterEnd) { AmountText(inCents = inLine.amount, inStyle = MaterialTheme.typography.bodyLarge) }
		Box {
			TextButton(onClick = { vMenu = true }, modifier = Modifier.semantics { contentDescription = "Rattacher ${inLine.name}" }) { Text("Rattacher") }
			DropdownMenu(expanded = vMenu, onDismissRequest = { vMenu = false }) {
				inCategories.forEach { inCategory ->
					DropdownMenuItem(text = { Text(inCategory.name) }, onClick = { vMenu = false; inController.attachBudgetLine(inLine.id, inCategory.id) })
				}
			}
		}
		Box(Modifier.width(40.dp)) {
			IconButton(onClick = { inController.setBudgetLines(inBudget.lines.filter { it.id != inLine.id }) }) { Icon(LineIcons.Close, contentDescription = "Retirer la ligne", modifier = Modifier.size(16.dp)) }
		}
	}
}
