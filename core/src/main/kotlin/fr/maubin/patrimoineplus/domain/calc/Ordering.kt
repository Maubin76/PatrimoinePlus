package fr.maubin.patrimoineplus.domain.calc

import fr.maubin.patrimoineplus.domain.model.Account
import fr.maubin.patrimoineplus.domain.model.Category
import java.text.Collator
import java.util.Locale

// Ordre d'affichage des listes : alphabétique par défaut (noms comparés à la
// française, sans tenir compte des accents ni des majuscules) ; les comptes
// sont rangés par type, puis par nom. Une liste réorganisée à la main (un
// ordre non nul) garde cet ordre manuel ; « Trier par nom » remet tous les
// ordres à zéro (format 11).

/*
	Comparaison de deux noms à la française : accents et majuscules ignorés
	d'abord, puis départagés (« Épargne » avant « epargne bis »), espaces
	autour ignorés.
*/
val kNameOrder: Comparator<String> = run {
	val vPrimary = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }		// sans accents ni majuscules
	val vTertiary = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.TERTIARY }	// pour départager
	Comparator<String> { inA, inB -> vPrimary.compare(inA.trim(), inB.trim()).takeIf { it != 0 } ?: vTertiary.compare(inA.trim(), inB.trim()) }
}

/*
	Éléments triés par nom (voir kNameOrder) ; ordre d'origine gardé à nom égal.
	inName : nom d'un élément
*/
fun <T> List<T>.sortedByName(inName: (T) -> String): List<T> = sortedWith(compareBy(kNameOrder, inName))

/*
	Vrai si une liste a été réorganisée à la main : au moins un ordre non nul.
	inOrders : ordres des éléments
*/
fun hasManualOrder(inOrders: List<Int>): Boolean = inOrders.any { it != 0 }

/*
	Comptes dans l'ordre d'affichage : par type (Courant, Épargne, Bourse,
	Immobilier, Collection, Crédit) puis par nom ; réorganisés à la main, dans
	cet ordre (puis par type et par nom à ordre égal).
*/
@JvmName("accountsInDisplayOrder")
fun List<Account>.inDisplayOrder(): List<Account>
{
	val vByTypeAndName = compareBy<Account> { it.type.ordinal }.then(compareBy(kNameOrder) { it.name })	// ordre alphabétique par type
	return if (hasManualOrder(map { it.sortOrder })) sortedWith(compareBy<Account> { it.sortOrder }.then(vByTypeAndName)) else sortedWith(vByTypeAndName)
}

/*
	Catégories dans l'ordre d'affichage : par nom ; réorganisées à la main,
	dans cet ordre (puis par nom à ordre égal).
*/
@JvmName("categoriesInDisplayOrder")
fun List<Category>.inDisplayOrder(): List<Category>
{
	val vByName = compareBy(kNameOrder) { inCategory: Category -> inCategory.name }	// ordre alphabétique
	return if (hasManualOrder(map { it.sortOrder })) sortedWith(compareBy<Category> { it.sortOrder }.then(vByName)) else sortedWith(vByName)
}

/*
	Ordre à donner à un nouvel élément : zéro tant que la liste est
	alphabétique (il prend sa place par son nom), sinon après le dernier.
	inOrders : ordres des éléments existants
*/
fun nextOrder(inOrders: List<Int>): Int = if (hasManualOrder(inOrders)) (inOrders.maxOrNull() ?: 0) + 1 else 0
