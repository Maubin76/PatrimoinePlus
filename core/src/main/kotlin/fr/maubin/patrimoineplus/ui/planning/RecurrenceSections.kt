package fr.maubin.patrimoineplus.ui.planning

import fr.maubin.patrimoineplus.domain.calc.kNameOrder
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.Recurrence
import fr.maubin.patrimoineplus.domain.model.RecurrenceSection
import fr.maubin.patrimoineplus.ui.budget.ExpenseTheme
import fr.maubin.patrimoineplus.ui.budget.themeOfCategory
import java.text.Normalizer

/*
	Section où ranger automatiquement une opération récurrente : virement →
	Virements ; catégorie ou libellé « Assurance… » → Assurances ; catégorie
	du domaine Logement du budget, ou libellé « Loyer… » → Logement ;
	catégorie du domaine Abonnements, ou libellé « Abonnement… » →
	Abonnements ; sinon Autres.
	inRec        : opération récurrente
	inCategories : catégories
	inDomains    : domaines choisis des catégories (budget) ; les autres sont tirés du nom
*/
fun autoSection(
	inRec        : Recurrence,
	inCategories : List<Category>,
	inDomains    : Map<String, ExpenseTheme> = emptyMap()
): RecurrenceSection
{
	if (inRec.toAccountId != null) return RecurrenceSection.TRANSFERS
	val vCategory = inCategories.firstOrNull { it.id == inRec.categoryId }				// catégorie
	val vDomain   = vCategory?.let { inDomains[it.id] ?: themeOfCategory(it.name) }		// domaine du budget
	val vWords    = listOfNotNull(vCategory?.name, inRec.label).map(::plain)			// noms sans accents ni majuscules
	return when
	{
		vWords.any { "assuranc" in it }                                       -> RecurrenceSection.INSURANCE
		vDomain == ExpenseTheme.HOUSING || plain(inRec.label).contains("loyer")       -> RecurrenceSection.HOUSING
		vDomain == ExpenseTheme.SUBSCRIPTIONS || plain(inRec.label).contains("abonnement") -> RecurrenceSection.SUBSCRIPTIONS
		else                                                                  -> RecurrenceSection.OTHER
	}
}

/*
	Section automatique d'une saisie de récurrence (proposée dans le choix
	« Section » tant qu'aucune n'est choisie).
	inForm       : saisie
	inCategories : catégories
	inDomains    : domaines choisis des catégories (budget)
*/
fun autoSection(
	inForm       : RecurrenceForm,
	inCategories : List<Category>,
	inDomains    : Map<String, ExpenseTheme> = emptyMap()
): RecurrenceSection =
	autoSection(
		Recurrence("", inForm.label, inForm.accountId.orEmpty(), inForm.toAccountId.takeIf { inForm.transfer }, inForm.categoryId.takeIf { !inForm.transfer }, 0, inForm.frequency, inForm.start),
		inCategories,
		inDomains
	)

/*
	Section d'une opération récurrente : celle choisie, sinon la section
	automatique (voir autoSection).
	inRec        : opération récurrente
	inCategories : catégories
	inDomains    : domaines choisis des catégories (budget)
*/
fun sectionOf(
	inRec        : Recurrence,
	inCategories : List<Category>,
	inDomains    : Map<String, ExpenseTheme> = emptyMap()
): RecurrenceSection = inRec.section ?: autoSection(inRec, inCategories, inDomains)

/*
	Opérations récurrentes rangées par section (Logement, Abonnements,
	Assurances, Virements, Autres ; sections vides écartées), puis par
	libellé à la française.
	inRecs       : opérations récurrentes
	inCategories : catégories
	inDomains    : domaines choisis des catégories (budget)
*/
fun groupRecurrences(
	inRecs       : List<Recurrence>,
	inCategories : List<Category>,
	inDomains    : Map<String, ExpenseTheme> = emptyMap()
): List<Pair<RecurrenceSection, List<Recurrence>>>
{
	val vBySection = inRecs.groupBy { sectionOf(it, inCategories, inDomains) }			// opérations par section
	return RecurrenceSection.entries.mapNotNull { inSection ->
		vBySection[inSection]?.sortedWith(compareBy(kNameOrder) { it.label })?.let { inSection to it }
	}
}

/*
	Texte sans accents ni majuscules.
	inText : texte
*/
private fun plain(inText: String): String =
	Normalizer.normalize(inText.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
