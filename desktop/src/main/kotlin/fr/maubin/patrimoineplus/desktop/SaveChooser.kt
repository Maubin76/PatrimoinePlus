package fr.maubin.patrimoineplus.desktop

import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane

/*
	Sélecteur de fichier à écrire (exports, copie des données) : un nom sans
	l'extension attendue la reçoit, et un fichier qui existe déjà n'est
	remplacé qu'après confirmation (« Remplacer » ou « Annuler » ; annuler
	laisse le sélecteur ouvert pour choisir un autre nom).
	inExtension : extension attendue, sans point ; vide pour aucune
	inConfirm   : demande de remplacer un fichier existant ; vrai pour le remplacer
*/
class SaveChooser(
	private val inExtension : String,
	private val inConfirm   : (File) -> Boolean = ::confirmReplace
) : JFileChooser()
{
	/*
		Fichier qui sera écrit pour un choix : le nom choisi, complété de
		l'extension attendue s'il ne l'a pas.
		inFile : fichier choisi
	*/
	fun target(inFile: File): File =
		if (inExtension.isEmpty() || inFile.name.endsWith(".$inExtension", ignoreCase = true)) inFile else File(inFile.parentFile, "${inFile.name}.$inExtension")

	/*
		Validation du choix : refusée si le fichier existe et que
		l'utilisateur ne veut pas le remplacer.
	*/
	override fun approveSelection()
	{
		val vFile = selectedFile?.let(::target)											// fichier qui serait écrit
		if (vFile != null && vFile.exists() && !inConfirm(vFile)) return
		super.approveSelection()
	}
}

/*
	Demande s'il faut remplacer un fichier existant ; vrai pour le remplacer.
	inFile : fichier existant
*/
fun confirmReplace(inFile: File): Boolean =
	JOptionPane.showOptionDialog(
		null,
		"« ${inFile.name} » existe déjà.\nVoulez-vous le remplacer ?",
		"Remplacer le fichier",
		JOptionPane.YES_NO_OPTION,
		JOptionPane.WARNING_MESSAGE,
		null,
		arrayOf("Remplacer", "Annuler"),
		"Annuler"
	) == 0
