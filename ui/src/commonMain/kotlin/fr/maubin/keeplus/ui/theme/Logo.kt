package fr.maubin.keeplus.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
	Logo de KeePlus, style « Ombre longue » : bouclier crème à tête pointue,
	« + » et ligne de structure en creux, ombre plate à 45°, sur un carré
	arrondi gris. Ses tracés (LogoShape.kt) sont générés par ci/icone.py, qui
	produit aussi toutes les icônes : l'appli et les icônes ont la même
	géométrie. Tout est décrit dans un carré de 100 unités.
*/

private const val kDetailMin = 24f														// côté (pixels) jusqu'auquel les creux sont omis (illisibles)

private val kGray  = Color(kLogoGray)														// fond
private val kDark  = Color(kLogoDark)														// ombre
private val kCream = Color(kLogoCream)														// bouclier

private val kTile      by lazy { Path().apply { addRoundRect(RoundRect(0f, 0f, 100f, 100f, CornerRadius(kLogoRound))) } }	// carré arrondi
private val kShield    by lazy { path(kLogoShield) }										// bouclier
private val kShadow    by lazy { path(kLogoShadow) }										// ombre longue
private val kPlus      by lazy { path(kLogoPlus) }											// « + » en creux
private val kStructure by lazy { path(kLogoStructure) }										// ligne de structure en creux

/*
	Tracé Compose d'un tracé SVG.
	inData : tracé SVG
*/
private fun path(inData: String): Path = PathParser().parsePathString(inData).toPath()

/*
	Bouclier évidé du « + » et de la ligne de structure (décor flou des
	écrans clés). Le bouclier occupe la même place que celui de l'ancien
	emblème dans le carré donné : 84 % de sa largeur, à 8 % du bord gauche
	et 5 % du haut.
	inSize   : côté du carré, en pixels
	inOrigin : coin haut gauche du carré
*/
fun shieldPath(
	inSize   : Float,
	inOrigin : Offset = Offset.Zero
): Path
{
	val vK = inSize * .84f / kLogoWidth															// pixels par unité du logo
	return path("$kLogoShield $kLogoPlus $kLogoStructure").apply {
		fillType = PathFillType.EvenOdd
		transform(Matrix().apply {
			translate(inOrigin.x + inSize * .08f - kLogoLeft * vK, inOrigin.y + inSize * .05f - kLogoTop * vK)
			scale(vK, vK)
		})
	}
}

/*
	Logo complet dans un carré de côté inSide, au coin haut gauche de la zone
	de dessin. En très petit, les creux sont omis plutôt qu'épaissis.
	inSide : côté (pixels)
*/
fun DrawScope.drawLogo(inSide: Float)
{
	val vK = inSide / 100f																		// pixels par unité
	withTransform({ scale(vK, vK, Offset.Zero) }) {
		clipPath(kTile) {
			drawRect(kGray, size = Size(100f, 100f))
			drawPath(kShadow, kDark)
			drawPath(kShield, kCream)
			if (inSide > kDetailMin)
			{
				drawPath(kPlus, kGray)
				drawPath(kStructure, kGray)
			}
		}
	}
}

/*
	Logo de KeePlus.
	inModifier : modificateur
	inSize     : côté du logo
*/
@Composable
fun KeeLogo(
	inModifier : Modifier = Modifier,
	inSize     : Dp       = 28.dp
)
{
	Canvas(inModifier.size(inSize)) { drawLogo(size.minDimension) }
}

/*
	Logo suivi du nom « KeePlus », en haut à gauche des écrans clés.
	inModifier : modificateur
*/
@Composable
fun KeeBrand(inModifier: Modifier = Modifier)
{
	Row(inModifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
		KeeLogo()
		BasicText("KeePlus", style = keeType().title)
	}
}
