package fr.maubin.keeplus.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import fr.maubin.keeplus.ui.theme.logoImage
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Test
import java.io.File

/*
	Image encodée en PNG.
	inImage : image
*/
private fun png(inImage: ImageBitmap): ByteArray = Image.makeFromBitmap(inImage.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes

/*
	Génère l'image de référence du logo (plaque d'aluminium et bouclier
	gravé) à partir de son dessin (module :ui). À relancer après toute
	retouche du logo ; le résultat est versionné. Les icônes de l'appli
	(Android, Windows) ont leur propre style et sont générées par ci/icone.py.
*/
class LogoAssetsTest
{
	/*
		Écrit l'image de référence du logo.
	*/
	@Test
	fun generateLogoAssets()
	{
		val vRoot = File("..")																	// racine du projet
		File(vRoot, "doc/logo").mkdirs()
		File(vRoot, "doc/logo/keeplus-logo.png").writeBytes(png(logoImage(1024)))
	}
}
