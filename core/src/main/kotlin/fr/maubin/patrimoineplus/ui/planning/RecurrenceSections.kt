package fr.maubin.patrimoineplus.ui.planning

import fr.maubin.patrimoineplus.domain.calc.kNameOrder
import fr.maubin.patrimoineplus.domain.model.Category
import fr.maubin.patrimoineplus.domain.model.Recurrence
import fr.maubin.patrimoineplus.domain.model.RecurrenceSection
import java.text.Normalizer

/*
	Section où ranger automatiquement une opération récurrente : virement →
	Virements ; catégorie ou libellé « Assurance… » ou « Mutuelle… » →
	Assurances ; catégorie « Logement… » ou libellé « Loyer… » → Logement ;
	catégorie ou libellé « Abonnement… » → Abonnements ; sinon Autres.
	inRec        : opération récurrente
	inCategories : catégories
*/
fun autoSection(
	inRec        : Recurrence,
	inCategories : List<Category>
): RecurrenceSection
{
	if (inRec.toAccountId != null) return RecurrenceSection.TRANSFERS
	val vCategory = inCategories.firstOrNull { it.id == inRec.categoryId }?.name?.let(::plain).orEmpty()	// catégorie, sans accents ni majuscules
	val vLabel    = plain(inRec.label)															// libellé, sans accents ni majuscules
	return when
	{
		listOf(vCategory, vLabel).any { "assuranc" in it || "mutuelle" in it }  -> RecurrenceSection.INSURANCE
		vCategory.startsWith("logement") || "loyer" in vLabel                   -> RecurrenceSection.HOUSING
		vCategory.startsWith("abonnement") || "abonnement" in vLabel            -> RecurrenceSection.SUBSCRIPTIONS
		else                                                                    -> RecurrenceSection.OTHER
	}
}

/*
	Section automatique d'une saisie de récurrence (proposée dans le choix
	« Section » tant qu'aucune n'est choisie).
	inForm       : saisie
	inCategories : catégories
*/
fun autoSection(
	inForm       : RecurrenceForm,
	inCategories : List<Category>
): RecurrenceSection =
	autoSection(
		Recurrence("", inForm.label, inForm.accountId.orEmpty(), inForm.toAccountId.takeIf { inForm.transfer }, inForm.categoryId.takeIf { !inForm.transfer }, 0, inForm.frequency, inForm.start),
		inCategories
	)

/*
	Section d'une opération récurrente : celle choisie, sinon la section
	automatique (voir autoSection).
	inRec        : opération récurrente
	inCategories : catégories
*/
fun sectionOf(
	inRec        : Recurrence,
	inCategories : List<Category>
): RecurrenceSection = inRec.section ?: autoSection(inRec, inCategories)

/*
	Opérations récurrentes rangées par section (Logement, Abonnements,
	Assurances, Virements, Autres ; sections vides écartées), puis par
	libellé à la française.
	inRecs       : opérations récurrentes
	inCategories : catégories
*/
fun groupRecurrences(
	inRecs       : List<Recurrence>,
	inCategories : List<Category>
): List<Pair<RecurrenceSection, List<Recurrence>>>
{
	val vBySection = inRecs.groupBy { sectionOf(it, inCategories) }			// opérations par section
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
