package fr.maubin.patrimoineplus.desktop.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.maubin.patrimoineplus.desktop.DesktopController
import fr.maubin.patrimoineplus.desktop.Panel
import fr.maubin.patrimoineplus.desktop.data.WorkspaceState
import fr.maubin.patrimoineplus.desktop.ui.components.Hint
import fr.maubin.patrimoineplus.domain.calc.amortization
import fr.maubin.patrimoineplus.domain.model.Recurrence
import fr.maubin.patrimoineplus.ui.components.AmountText
import fr.maubin.patrimoineplus.ui.components.Tile
import fr.maubin.patrimoineplus.ui.icons.CategoryIcons
import fr.maubin.patrimoineplus.ui.planning.RecurrenceForm
import fr.maubin.patrimoineplus.ui.planning.editRecurrenceForm
import fr.maubin.patrimoineplus.ui.planning.nextOccurrence
import java.time.format.DateTimeFormatter
import java.util.Locale
import fr.maubin.patrimoineplus.ui.components.operationAccent
import fr.maubin.patrimoineplus.ui.components.accountAccent
import fr.maubin.patrimoineplus.domain.model.AccountType
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import fr.maubin.patrimoineplus.ui.components.GhostButton
import fr.maubin.patrimoineplus.ui.planning.groupRecurrences
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

private val kDay = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRANCE)			// date d'une échéance

/*
	Opérations récurrentes : une tuile par section (Logement, Abonnements,
	Assurances, Virements, Autres ; sections vides masquées), opérations par
	libellé (comptes, fréquence, prochaine échéance, montant), création et
	modification dans le panneau ;
	mensualités des crédits, rappelées en lecture seule. Chaque échéance est
	créée automatiquement à sa date, sur le PC comme sur le téléphone.
	Section de l'écran Opérations, sous la saisie rapide.
	inSpace      : données
	inController : contrôleur
*/
@Composable
fun RecurringSection(
	inSpace      : WorkspaceState,
	inController : DesktopController
)
{
	val vData  = inSpace.data																// données
	val vNames = vData.accounts.associate { it.id to it.name }								// noms des comptes
	val vToday = inSpace.today																// date du jour
	val vBudget by inController.budget.collectAsState()										// budget (domaines des catégories)
	val vGroups = remember(vData.recurrences, vData.categories, vBudget) { groupRecurrences(vData.recurrences, vData.categories, vBudget.domains) }	// par section, puis par libellé
	Column(
		modifier            = Modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(20.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Column(Modifier.weight(1f)) {
				Text("Récurrences", style = MaterialTheme.typography.headlineSmall)
			}
			Spacer(Modifier.width(24.dp))
			GhostButton(onClick = { inController.openPanel(Panel.Recurring(RecurrenceForm(start = vToday.plusDays(1), accountId = vData.accounts.firstOrNull { !it.archived && !it.type.isProperty }?.id))) }) { Text("Nouvelle récurrence") }
		}
		if (vGroups.isEmpty())
		{
			Tile(inTitle = "Opérations récurrentes") { Hint("Aucune récurrence. Créez-en une ici, ou choisissez « Répéter » en saisissant une opération.") }
		}
		vGroups.forEach { (inSection, inRecs) ->
			Tile(
				inTitle  = inSection.label,
				inAction = { Text("${inRecs.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
			) {
				inRecs.forEachIndexed { inIndex, inRec ->
					if (inIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
					val vNext = nextOccurrence(inRec, vToday)											// prochaine échéance
					val vCat  = vData.categories.firstOrNull { it.id == inRec.categoryId }			// catégorie
					Row(
						modifier          = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Modifier") { inController.openPanel(Panel.Recurring(editRecurrenceForm(inRec, vData.categories))) }.padding(horizontal = 8.dp, vertical = 8.dp),
						verticalAlignment = Alignment.CenterVertically
					) {
						val vBadge = operationAccent(inRec.amountCents)								// entrée ou sortie (thème Coloré)
						Box(Modifier.size(32.dp).clip(CircleShape).background(vBadge?.first ?: Color.Transparent), contentAlignment = Alignment.Center) {
							Icon(CategoryIcons.of(vCat?.icon ?: "repeat"), contentDescription = null, tint = vBadge?.second ?: LocalContentColor.current, modifier = Modifier.size(20.dp))
						}
						Spacer(Modifier.width(16.dp))
						Column(Modifier.weight(1f)) {
							Text(inRec.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text(
								text     = listOfNotNull(
									vNames[inRec.accountId].orEmpty() + (inRec.toAccountId?.let { " → ${vNames[it].orEmpty()}" } ?: vCat?.let { " · ${it.name}" }.orEmpty()),
									inRec.frequency.label,
									vNext?.let { "prochaine le ${it.format(kDay)}" } ?: "terminée"
								).joinToString(" · "),
								style    = MaterialTheme.typography.bodyMedium,
								color    = MaterialTheme.colorScheme.onSurfaceVariant,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis
							)
						}
						AmountText(inCents = inRec.amountCents, inStyle = MaterialTheme.typography.bodyLarge, inShowPlusSign = inRec.toAccountId == null)
					}
				}
			}
		}
		if (vData.loans.isNotEmpty())
		{
			Tile(inTitle = "Mensualités de crédit", inAccent = accountAccent(AccountType.LOAN)) {
				vData.loans.forEach { inLoan ->
					val vNext = amortization(inLoan).firstOrNull { it.date.isAfter(vToday) }			// prochaine mensualité
					Row(
						modifier          = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Ouvrir le crédit") { inController.openAccount(inLoan.accountId) }.padding(horizontal = 8.dp, vertical = 8.dp),
						verticalAlignment = Alignment.CenterVertically
					) {
						Column(Modifier.weight(1f)) {
							Text(vNames[inLoan.accountId].orEmpty(), style = MaterialTheme.typography.bodyLarge)
							Text(
								"Depuis ${vNames[inLoan.payFrom].orEmpty()} · " + (vNext?.let { "mensualité ${it.index}/${inLoan.months} le ${it.date.format(kDay)}" } ?: "remboursé"),
								style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
							)
						}
						vNext?.let { AmountText(inCents = -it.total, inStyle = MaterialTheme.typography.bodyLarge) }
					}
				}
			}
		}
	}
}
