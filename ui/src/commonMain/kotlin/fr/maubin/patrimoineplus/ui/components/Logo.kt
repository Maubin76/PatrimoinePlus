package fr.maubin.patrimoineplus.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// Logo « ombre longue », le même en clair et en sombre : trois aplats, sans
// dégradé ni contour. Géométrie identique à celle de ci/icone.py (icônes du
// téléphone et du PC) : garder les constantes identiques des deux côtés.
private val kViolet        = Color(0xFF3C2E60)										// fond (teinte de #AFA4CE, luminosité 28 %)
private val kShadowColor   = Color(0xFF302749)										// ombre : le fond, 6 points plus sombre
private val kCream         = Color(0xFFF4F2EE)										// carte bancaire, crème

private const val kCenterX     = 47f												// centre de la carte, repère 0..100 de la tuile
private const val kCenterY     = 48.5f
private const val kCardW       = 50f												// largeur de la carte
private const val kCardH       = 31.55f												// hauteur de la carte
private const val kCardR       = 2.5f												// rayon des coins de la carte
private const val kTilt        = -12f												// inclinaison de la carte, en degrés
private val kChip              = floatArrayOf(-19f, -6.4f, 7.6f, 6f)				// puce en creux : x, y, largeur, hauteur (repère de la carte)
private val kLine              = floatArrayOf(-19f, 5.6f, 36f, 1.7f)				// ligne du numéro en creux
private const val kShadowLength = 140f												// longueur de l'ombre, au-delà de la tuile
private const val kTileRadius  = 0.225f												// coins de la tuile, en part du côté

private val kIntroEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)						// courbe de l'allongement de l'ombre

/*
	Logo dessiné : tuile violette aux coins arrondis, carte bancaire crème
	inclinée (puce et ligne du numéro en creux) et son ombre longue à 45°.
	Construction selon inIntro (écran de connexion du téléphone) : la tuile et
	la carte d'abord, comme l'écran de démarrage du système, puis l'ombre
	s'allonge jusqu'au bord.
	inSize  : côté de la tuile
	inIntro : avancement de la construction, de 0 (sans ombre) à 1 (logo complet)
*/
@Composable
fun PatrimoineLogo(
	inSize  : Dp,
	inIntro : Float = 1f
)
{
	Canvas(Modifier.size(inSize).semantics { contentDescription = "Logo PatrimoinePlus" }) {
		drawLogo(this, inIntro)
	}
}

/*
	Point de la carte (repère de la carte, origine en son centre) dans le
	repère 0..100 de la tuile, une fois la carte inclinée.
	inX : abscisse dans la carte
	inY : ordonnée dans la carte
*/
private fun cardPoint(
	inX : Float,
	inY : Float
): Offset
{
	val vA = kTilt * PI / 180.0															// inclinaison en radians
	return Offset(kCenterX + inX * cos(vA).toFloat() - inY * sin(vA).toFloat(), kCenterY + inX * sin(vA).toFloat() + inY * cos(vA).toFloat())
}

/*
	Ombre longue de la carte, repère 0..100 : parallélogramme entre ses deux
	points d'appui de part et d'autre de la diagonale, prolongé à 45° vers le
	bas à droite.
	inLength : longueur de l'ombre
*/
private fun shadowPath(inLength: Float): Path
{
	val vHalfW   = kCardW / 2f - kCardR													// centres des coins de la carte
	val vHalfH   = kCardH / 2f - kCardR
	val vCenters = listOf(cardPoint(-vHalfW, -vHalfH), cardPoint(vHalfW, -vHalfH), cardPoint(-vHalfW, vHalfH), cardPoint(vHalfW, vHalfH))
	val vN       = Offset(1f, -1f) / sqrt(2f)											// perpendiculaire à la diagonale
	val vHigh    = vCenters.maxBy { it.x * vN.x + it.y * vN.y } + vN * kCardR			// point d'appui haut droit
	val vLow     = vCenters.minBy { it.x * vN.x + it.y * vN.y } - vN * kCardR			// point d'appui bas gauche
	val vMove    = Offset(inLength, inLength)											// prolongement à 45°
	return Path().apply {
		moveTo(vHigh.x, vHigh.y)
		lineTo(vHigh.x + vMove.x, vHigh.y + vMove.y)
		lineTo(vLow.x + vMove.x, vLow.y + vMove.y)
		lineTo(vLow.x, vLow.y)
		close()
	}
}

/*
	Dessine le logo sur toute la zone.
	inScope : zone de dessin (carrée)
	inIntro : avancement de la construction, de 0 à 1
*/
private fun drawLogo(
	inScope : DrawScope,
	inIntro : Float
) = with(inScope)
{
	val vU      = size.minDimension / 100f												// une unité du repère 0..100
	fun p(inX: Float, inY: Float) = Offset(inX * vU, inY * vU)						// point du repère
	val vShadow = kIntroEase.transform(((inIntro - 0.1f) / 0.9f).coerceIn(0f, 1f))	// allongement de l'ombre
	val vTile   = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(kTileRadius * size.minDimension))) }	// contour de la tuile
	clipPath(vTile) {
		drawRect(kViolet)
		if (vShadow > 0f)
		{
			val vPath = shadowPath(kShadowLength * vShadow)									// ombre, repère 0..100
			vPath.transform(Matrix().apply { scale(vU, vU) })
			drawPath(vPath, kShadowColor)
		}
		rotate(kTilt, p(kCenterX, kCenterY)) {
			drawRoundRect(kCream, p(kCenterX - kCardW / 2f, kCenterY - kCardH / 2f), Size(kCardW * vU, kCardH * vU), CornerRadius(kCardR * vU))
			listOf(kChip, kLine).forEach { inHole ->
				drawRect(kViolet, p(kCenterX + inHole[0], kCenterY + inHole[1]), Size(inHole[2] * vU, inHole[3] * vU))
			}
		}
	}
}
