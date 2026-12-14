package fr.maubin.patrimoineplus.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.maubin.patrimoineplus.ui.components.PatrimoineLogo
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/*
	Logo « ombre longue » (carte bancaire crème sur violet) : construction de
	l'ombre, et icône du PC (icone.png, produite par ci/icone.py) fidèle au
	logo dessiné. Captures logo-*.png.
*/
class LogoTest
{
	/*
		Rend un contenu dans une image hors écran.
		inWidth   : largeur en pixels
		inHeight  : hauteur en pixels
		inContent : contenu
	*/
	private fun render(
		inWidth   : Int,
		inHeight  : Int,
		inContent : @androidx.compose.runtime.Composable () -> Unit
	) : Image
	{
		val vScene = ImageComposeScene(width = inWidth, height = inHeight, density = Density(1f)) { inContent() }	// scène hors écran
		val vImage = vScene.render(1_000_000_000L)								// image rendue
		vScene.close()
		return vImage
	}

	/*
		Enregistre une image dans les captures.
		inImage : image
		inName  : nom du fichier, sans extension
	*/
	private fun save(
		inImage : Image,
		inName  : String
	) : File
	{
		File("build/captures-desktop").mkdirs()
		val vFile = File("build/captures-desktop/$inName.png")						// fichier écrit
		vFile.writeBytes(inImage.encodeToData(EncodedImageFormat.PNG)!!.bytes)
		return vFile
	}

	/*
		Planche de la construction à cinq instants, et rendu de l'icône en
		grand. Au départ (comme l'écran de démarrage) : tuile et carte, sans
		ombre ; à la fin : l'ombre à 45° jusqu'au bord, coins transparents.
	*/
	@Test
	fun construction()
	{
		save(render(5 * 220 + 60, 240) {
			Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { PatrimoineLogo(220.dp, it) }
			}
		}, "logo-construction")
		val vIcon  = ImageIO.read(save(render(1024, 1024) { PatrimoineLogo(1024.dp) }, "logo-icone-1024"))	// icône en grand
		val vStart = ImageIO.read(save(render(1024, 1024) { PatrimoineLogo(1024.dp, 0f) }, "logo-depart"))	// départ : sans ombre
		assertEquals(0, vIcon.getRGB(2, 2) ushr 24)										// coins transparents
		assertEquals(0xFF3C2E60.toInt(), vStart.getRGB(512, 80))						// tuile violette dès le départ
		assertEquals(0xFFF4F2EE.toInt(), vStart.getRGB(481, 497))						// carte crème dès le départ
		assertEquals(0xFF3C2E60.toInt(), vStart.getRGB(819, 870))						// pas d'ombre au départ
		assertEquals(0xFF302749.toInt(), vIcon.getRGB(819, 870))						// ombre à la fin, en bas à droite
		assertEquals(0xFF3C2E60.toInt(), vIcon.getRGB(200, 900))						// rien en bas à gauche
	}

	/*
		L'icône du PC (icone.png, 256 px, produite par ci/icone.py) reprend le
		logo dessiné : écart moyen de moins de 6 niveaux par canal.
	*/
	@Test
	fun desktopIconMatchesLogo()
	{
		val vDrawn = ImageIO.read(save(render(256, 256) { PatrimoineLogo(256.dp) }, "logo-icone-256"))	// logo dessiné
		val vShip  = ImageIO.read(checkNotNull(javaClass.classLoader.getResourceAsStream("icone.png")))	// icône livrée
		var vGap   = 0L																	// somme des écarts
		for (inY in 0 until 256) for (inX in 0 until 256)
		{
			val vA = vDrawn.getRGB(inX, inY)											// pixel dessiné
			val vB = vShip.getRGB(inX, inY)												// pixel livré
			for (inShift in listOf(0, 8, 16, 24)) vGap += abs(((vA ushr inShift) and 0xFF) - ((vB ushr inShift) and 0xFF))
		}
		assertTrue("écart moyen ${vGap / (256 * 256 * 4)}", vGap / (256 * 256 * 4) < 6)
	}
}
