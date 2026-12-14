package fr.maubin.patrimoineplus.ui

import fr.maubin.patrimoineplus.data.backup.BackupRead
import fr.maubin.patrimoineplus.data.backup.readBackupXlsx
import fr.maubin.patrimoineplus.data.backup.toDto
import fr.maubin.patrimoineplus.data.backup.toDomain
import fr.maubin.patrimoineplus.data.backup.writeBackupXlsx
import fr.maubin.patrimoineplus.data.demoBackupFile
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import fr.maubin.patrimoineplus.domain.model.Frequency
import fr.maubin.patrimoineplus.domain.model.Recurrence
import fr.maubin.patrimoineplus.domain.model.RecurrenceSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.planning.RecurrenceForm
import fr.maubin.patrimoineplus.ui.planning.autoSection
import fr.maubin.patrimoineplus.ui.planning.buildRecurrence
import fr.maubin.patrimoineplus.ui.planning.editRecurrenceForm
import fr.maubin.patrimoineplus.ui.planning.groupRecurrences
import fr.maubin.patrimoineplus.ui.planning.sectionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/*
	Sections des opérations récurrentes : rangement automatique (virement,
	assurance, logement, abonnement, autres), domaine du budget pris en
	compte, section choisie qui l'emporte ; sections dans l'ordre, vides
	écartées, opérations par libellé ; section gardée par la saisie et dans
	le classeur (format 11).
*/
class RecurrenceSectionsTest
{
	private val kStart    = LocalDate.parse("2026-11-01")											// première échéance
	private val kHousing  = Category("logement", "Logement", "home", CategoryKind.EXPENSE)		// domaine Logement
	private val kSubs     = Category("abos", "Abonnements", "repeat", CategoryKind.EXPENSE)		// domaine Abonnements
	private val kInsure   = Category("assur", "Assurances", "shield", CategoryKind.EXPENSE)		// assurances
	private val kTransport = Category("transport", "Transport", "car", CategoryKind.EXPENSE)	// autre dépense
	private val kSalary   = Category("salaire", "Salaire", "work", CategoryKind.INCOME)			// revenu
	private val kCats     = listOf(kHousing, kSubs, kInsure, kTransport, kSalary)				// catégories

	/*
		Opération récurrente de test.
		inLabel    : libellé
		inCategory : catégorie ; null pour un virement
		inSection  : section choisie ; null : automatique
	*/
	private fun rec(
		inLabel    : String,
		inCategory : Category?,
		inSection  : RecurrenceSection? = null
	): Recurrence =
		Recurrence(inLabel, inLabel, "courant", if (inCategory == null) "livret" else null, inCategory?.id, -1_000, Frequency.MONTHLY, kStart, section = inSection)

	/*
		Rangement automatique : virement, assurance (catégorie ou libellé),
		logement (domaine ou libellé « Loyer »), abonnement, autres ; domaine
		choisi dans le budget ; section choisie qui l'emporte.
	*/
	@Test
	fun automaticSections()
	{
		assertEquals(RecurrenceSection.TRANSFERS, sectionOf(rec("Épargne du mois", null), kCats))
		assertEquals(RecurrenceSection.INSURANCE, sectionOf(rec("Habitation", kInsure), kCats))
		assertEquals(RecurrenceSection.INSURANCE, sectionOf(rec("Assurance auto", kTransport), kCats))
		assertEquals(RecurrenceSection.HOUSING, sectionOf(rec("Charges", kHousing), kCats))
		assertEquals(RecurrenceSection.HOUSING, sectionOf(rec("Loyer du garage", kTransport), kCats))
		assertEquals(RecurrenceSection.SUBSCRIPTIONS, sectionOf(rec("Musique", kSubs), kCats))
		assertEquals(RecurrenceSection.OTHER, sectionOf(rec("Salaire", kSalary), kCats))
		assertEquals(RecurrenceSection.OTHER, sectionOf(rec("Essence", kTransport), kCats))
		assertEquals(RecurrenceSection.SUBSCRIPTIONS, sectionOf(rec("Péage", kTransport), kCats, mapOf(kTransport.id to ExpenseTheme.SUBSCRIPTIONS)))
		assertEquals(RecurrenceSection.OTHER, sectionOf(rec("Musique", kSubs, RecurrenceSection.OTHER), kCats))
	}

	/*
		Groupes : sections dans l'ordre (Logement, Abonnements, Assurances,
		Virements, Autres), vides écartées, opérations par libellé.
	*/
	@Test
	fun groups()
	{
		val vRecs   = listOf(rec("Salaire", kSalary), rec("Vidéo", kSubs), rec("Épargne", null), rec("Musique", kSubs), rec("Assurance auto", kTransport), rec("Loyer", kHousing))	// récurrences
		val vGroups = groupRecurrences(vRecs, kCats)											// groupes
		assertEquals(listOf(RecurrenceSection.HOUSING, RecurrenceSection.SUBSCRIPTIONS, RecurrenceSection.INSURANCE, RecurrenceSection.TRANSFERS, RecurrenceSection.OTHER), vGroups.map { it.first })
		assertEquals(listOf("Musique", "Vidéo"), vGroups[1].second.map { it.label })
		assertTrue(groupRecurrences(emptyList(), kCats).isEmpty())
	}

	/*
		Saisie : section automatique proposée d'après la saisie, section
		choisie gardée à l'enregistrement et à la modification ; classeur :
		section relue, vide pour une section automatique.
	*/
	@Test
	fun formAndWorkbook()
	{
		val vForm = RecurrenceForm(label = "Assurance habitation", amount = "30", accountId = "courant", categoryId = kHousing.id, start = kStart)	// saisie
		assertEquals(RecurrenceSection.INSURANCE, autoSection(vForm, kCats))
		val vRec  = buildRecurrence(vForm.copy(section = RecurrenceSection.HOUSING))			// section choisie
		assertEquals(RecurrenceSection.HOUSING, vRec.section)
		assertEquals(RecurrenceSection.HOUSING, editRecurrenceForm(vRec, kCats).section)
		val vDemo = demoBackupFile()																// démonstration
		val vFile = vDemo.copy(recurrences = vDemo.recurrences.mapIndexed { inIndex, inRec -> if (inIndex == 0) inRec.copy(section = RecurrenceSection.INSURANCE.name) else inRec })	// une section choisie
		val vOut  = ByteArrayOutputStream().also { writeBackupXlsx(vFile, it) }				// classeur
		val vRead = (readBackupXlsx(ByteArrayInputStream(vOut.toByteArray())) as BackupRead.Valid).file	// relu
		assertEquals(vFile.recurrences.sortedBy { it.id }, vRead.recurrences.sortedBy { it.id })
		assertEquals(vRec, vRec.toDto().toDomain())
	}
}
