package fr.maubin.patrimoineplus.domain.calc

import fr.maubin.patrimoineplus.data.backup.BackupRead
import fr.maubin.patrimoineplus.data.backup.decodeBackup
import fr.maubin.patrimoineplus.data.backup.encodeBackup
import fr.maubin.patrimoineplus.data.backupFileOf
import fr.maubin.patrimoineplus.data.demo.buildDemoData
import fr.maubin.patrimoineplus.data.edit.DataEditor
import fr.maubin.patrimoineplus.data.edit.EditResult
import fr.maubin.patrimoineplus.data.toDataSet
import fr.maubin.patrimoineplus.domain.model.Account
import fr.maubin.patrimoineplus.domain.model.AccountType
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.CategoryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/*
	Ordre d'affichage : noms comparés à la française (accents et majuscules
	ignorés), comptes par type puis par nom, catégories par nom ; un ordre
	manuel (non nul) l'emporte ; un nouvel élément prend 0 dans une liste
	alphabétique, la suite dans une liste réorganisée ; « Trier par nom »
	remet tout à zéro ; un fichier d'avant le format 11 est relu dans
	l'ordre alphabétique, la démonstration aussi.
*/
class OrderingTest
{
	private val kEditor = DataEditor(Clock.fixed(Instant.parse("2026-10-12T09:00:00Z"), ZoneOffset.UTC))	// éditeur à horloge figée

	/*
		Noms : « Épargne » entre « eau » et « Frais », sans tenir compte des
		majuscules ni des accents ; listes triées par nom.
	*/
	@Test
	fun names()
	{
		assertEquals(listOf("Alimentation", "eau", "Épargne", "Frais", "loisirs"), listOf("loisirs", "Frais", "Épargne", "eau", "Alimentation").sortedWith(kNameOrder))
		assertEquals(listOf("abc", "Abc"), listOf("Abc", "abc").sortedWith(kNameOrder))
		assertEquals(listOf("Alex", "Moi", "Sam"), listOf("Sam", "Moi", "Alex").sortedByName { it })
	}

	/*
		Comptes par type puis par nom ; ordre manuel respecté ; catégories par
		nom, ou dans leur ordre manuel.
	*/
	@Test
	fun displayOrder()
	{
		val vAccounts = listOf(
			Account("1", "Livret A", AccountType.SAVINGS),
			Account("2", "PEA", AccountType.BROKERAGE),
			Account("3", "Compte joint", AccountType.CHECKING),
			Account("4", "Banque en ligne", AccountType.CHECKING),
			Account("5", "Épargne logement", AccountType.SAVINGS)
		)																			// comptes, ordres à zéro
		assertEquals(listOf("Banque en ligne", "Compte joint", "Épargne logement", "Livret A", "PEA"), vAccounts.inDisplayOrder().map { it.name })
		val vManual = vAccounts.mapIndexed { inIndex, inAccount -> inAccount.copy(sortOrder = vAccounts.size - inIndex) }	// réorganisés à l'envers
		assertEquals(listOf("Épargne logement", "Banque en ligne", "Compte joint", "PEA", "Livret A"), vManual.inDisplayOrder().map { it.name })
		val vCategories = listOf(Category("a", "Transport", "car", CategoryKind.EXPENSE), Category("b", "Alimentation", "cart", CategoryKind.EXPENSE), Category("c", "Écoles", "school", CategoryKind.EXPENSE))	// catégories
		assertEquals(listOf("Alimentation", "Écoles", "Transport"), vCategories.inDisplayOrder().map { it.name })
		val vManualCats = listOf(vCategories[0].copy(sortOrder = 1), vCategories[1].copy(sortOrder = 3), vCategories[2].copy(sortOrder = 2))	// réorganisées
		assertEquals(listOf("Transport", "Écoles", "Alimentation"), vManualCats.inDisplayOrder().map { it.name })
		assertEquals(0, nextOrder(listOf(0, 0, 0)))
		assertEquals(4, nextOrder(listOf(1, 3, 2)))
		assertFalse(hasManualOrder(emptyList()))
	}

	/*
		Éditeur : nouveau compte à 0, réorganisation à partir de 1, compte
		ajouté ensuite à la fin, « Trier par nom » remet tout à zéro ; idem
		pour les catégories d'une nature.
	*/
	@Test
	fun editor()
	{
		val vFile    = backupFileOf(buildDemoData(LocalDate.parse("2026-10-08")))		// démonstration
		assertTrue(vFile.accounts.all { it.sortOrder == 0 } && vFile.categories.all { it.sortOrder == 0 })
		val vCreated = (kEditor.createAccount(vFile, "Assurance vie", AccountType.SAVINGS, null, 100, null) as EditResult.Done)	// nouveau compte
		assertEquals(0, vCreated.file.accounts.single { it.id == vCreated.id }.sortOrder)
		val vIds     = vCreated.file.toDataSet().accounts.map { it.id }.reversed()		// ordre inversé
		val vManual  = (kEditor.reorderAccounts(vCreated.file, vIds) as EditResult.Done).file	// réorganisé
		assertEquals(vIds, vManual.toDataSet().accounts.map { it.id })
		assertEquals((1..vIds.size).toList(), vManual.accounts.map { it.sortOrder }.sorted())
		val vAdded   = (kEditor.createAccount(vManual, "Coffre", AccountType.SAVINGS, null, 100, null) as EditResult.Done)	// ajouté à la liste réorganisée
		assertEquals(vAdded.id, vAdded.file.toDataSet().accounts.last().id)
		val vSorted  = (kEditor.sortAccountsByName(vAdded.file) as EditResult.Done).file	// remis par nom
		assertTrue(vSorted.accounts.all { it.sortOrder == 0 })
		assertEquals(vSorted.toDataSet().accounts, vSorted.toDataSet().accounts.inDisplayOrder())
		val vExpenses = vSorted.toDataSet().categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id }	// dépenses, par nom
		val vCatManual = (kEditor.reorderCategories(vSorted, vExpenses.reversed()) as EditResult.Done).file	// réorganisées
		assertEquals(vExpenses.reversed(), vCatManual.toDataSet().categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id })
		val vCatSorted = (kEditor.sortCategoriesByName(vCatManual, CategoryKind.EXPENSE) as EditResult.Done).file	// remises par nom
		assertEquals(vExpenses, vCatSorted.toDataSet().categories.filter { it.kind == CategoryKind.EXPENSE }.map { it.id })
	}

	/*
		Fichier d'avant le format 11 : ordres remis à zéro à la lecture ;
		un fichier du format 11 garde son ordre manuel.
	*/
	@Test
	fun olderFileIsReadByName()
	{
		val vFile  = backupFileOf(buildDemoData(LocalDate.parse("2026-10-08"))).let { inFile -> inFile.copy(accounts = inFile.accounts.mapIndexed { inIndex, it -> it.copy(sortOrder = inIndex + 1) }) }	// ordre manuel
		val vOld   = (decodeBackup(encodeBackup(vFile.copy(version = 10))) as BackupRead.Valid).file	// relu comme un fichier du format 10
		assertTrue(vOld.accounts.all { it.sortOrder == 0 })
		val vNew   = (decodeBackup(encodeBackup(vFile)) as BackupRead.Valid).file					// format 11
		assertEquals(vFile.accounts.map { it.sortOrder }, vNew.accounts.map { it.sortOrder })
	}
}
