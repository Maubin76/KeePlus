package fr.maubin.keeplus.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import fr.maubin.keeplus.ui.AppController
import fr.maubin.keeplus.ui.AppScreen
import fr.maubin.keeplus.ui.screens.CreateScreen
import fr.maubin.keeplus.ui.screens.HeroTitle
import fr.maubin.keeplus.ui.screens.KeyScreen
import fr.maubin.keeplus.ui.screens.UnlockScreen
import fr.maubin.keeplus.ui.screens.VaultScreen
import fr.maubin.keeplus.ui.screens.VaultSettings
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import fr.maubin.keeplus.ui.screens.WelcomeScreen
import fr.maubin.keeplus.ui.theme.KeePlusTheme
import fr.maubin.keeplus.vault.VaultStore
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File

/*
	Rendu hors écran des écrans clés, en PNG dans build/previews, au format
	téléphone et au format PC, pour vérifier la direction artistique sans
	lancer l'appli.
*/
class PreviewRenderTest
{
	/*
		Rend un écran aux deux formats.
		inName    : nom des fichiers
		inContent : écran
	*/
	private fun render(
		inName    : String,
		inContent : @Composable () -> Unit
	)
	{
		val vDir = File("build/previews").apply { mkdirs() }								// dossier des rendus
		for ((vFormat, vSize) in listOf("telephone" to (412 to 892), "pc" to (1100 to 760)))
		{
			ImageComposeScene(vSize.first, vSize.second) { KeePlusTheme { inContent() } }.use { vScene ->
				vScene.render()
				val vImage = vScene.render(1_000_000_000L)										// image après chargement des polices
				File(vDir, "$inName-$vFormat.png").writeBytes(vImage.encodeToData(EncodedImageFormat.PNG)!!.bytes)
			}
		}
	}

	/*
		Logo dessiné par l'appli (tracés générés par ci/icone.py), aux tailles
		des écrans et en grand : il doit être identique à l'icône.
	*/
	@Test
	fun renderLogo()
	{
		val vDir = File("build/previews").apply { mkdirs() }								// dossier des rendus
		ImageComposeScene(420, 260) {
			KeePlusTheme {
				androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
					for (vSize in listOf(24, 28, 44, 220)) fr.maubin.keeplus.ui.theme.KeeLogo(inSize = vSize.dp)
				}
			}
		}.use { vScene ->
			File(vDir, "logo.png").writeBytes(vScene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes)
		}
	}

	/*
		Fenêtre « nouvelle version disponible », par-dessus le coffre de démonstration.
	*/
	@Test
	fun renderUpdateDialog()
	{
		val vRelease = fr.maubin.keeplus.update.Release("1.1", 2, listOf(fr.maubin.keeplus.update.ReleaseAsset("KeePlus-1.1-windows.zip", 78_000_000, "http://127.0.0.1/", null)))	// release simulée
		val vManager = fr.maubin.keeplus.ui.update.UpdateManager(
			object : fr.maubin.keeplus.ui.update.UpdateInstaller
			{
				override val platform = fr.maubin.keeplus.update.UpdatePlatform.WINDOWS
				override val version  = "1.0"
				override val autoCheck = true
				override val notice: String? = null
				override val action   = "Mettre à jour"
				override fun target(inAsset: fr.maubin.keeplus.update.ReleaseAsset) = File("build/tmp/maj.zip")
				override suspend fun install(inFile: File) = fr.maubin.keeplus.ui.update.InstallStep.Started
			},
			{ true }, { "" }, {}, { vRelease }
		)																						// mises à jour simulées
		vManager.checkNow {}
		runBlocking { kotlinx.coroutines.withTimeout(5_000) { while (vManager.state == null) kotlinx.coroutines.delay(20) } }
		render("mise-a-jour") { fr.maubin.keeplus.ui.update.UpdateDialog(vManager) }
	}

	/*
		Accueil, création, déverrouillage (avec une erreur) et vague de la grille ;
		appareils ouverts depuis l'accueil, pour recevoir le coffre du téléphone.
	*/
	@Test
	fun renderKeyScreens()
	{
		render("accueil") { WelcomeScreen(null, false, {}, {}, {}, "C:\\Users\\camille\\AppData\\Roaming\\KeePlus", {}, {}) }
		val vRoot       = kotlin.io.path.createTempDirectory("keeplus").toFile()					// dossier d'essai, sans coffre
		val vStore      = VaultStore(File(vRoot, "coffre.kdbx"))									// coffre absent
		val vController = AppController(vStore, { null }).apply { showDevices = true }				// appli sur l'accueil, appareils ouverts
		val vSync       = fr.maubin.keeplus.sync.PcSync(File(vRoot, "appareils.json"), vStore, "PC du salon", "test", { emptyList() }, { listOf("192.168.1.20") })	// synchronisation à l'arrêt
		render("accueil-appareils") { fr.maubin.keeplus.ui.KeePlusApp(vController, inDevices = { DevicesPanel(vSync, inWaiting = true) {} }) }
		File(vRoot, "verrouille").mkdirs()
		File(vRoot, "verrouille/appareils.json").writeText(
			"{\"deviceId\":\"pc\",\"phones\":[{\"id\":\"t1\",\"name\":\"Pixel 10\",\"key\":\"a2V5\",\"pairedAt\":0,\"lastSync\":1765790000000}," +
				"{\"id\":\"t2\",\"name\":\"Galaxy S25\",\"key\":\"a2V5\",\"pairedAt\":0}]}"
		)
		val vLocked     = VaultStore(File(vRoot, "verrouille/coffre.kdbx")).also { runBlocking { it.create("Perso", "un mot de passe solide") } }	// coffre verrouillé
		val vLockedApp  = AppController(vLocked, { null }).apply { showDevices = true }				// appli verrouillée, appareils ouverts
		val vPaired     = fr.maubin.keeplus.sync.PcSync(File(vRoot, "verrouille/appareils.json"), vLocked, "PC du salon", "test", { emptyList() }, { emptyList() })	// deux téléphones appairés
		render("verrouille-appareils") { fr.maubin.keeplus.ui.KeePlusApp(vLockedApp, inDevices = { DevicesPanel(vPaired) {} }) }
		render("creation") { CreateScreen(null, false, {}, { _, _ -> null }, {}) }
		render("deverrouillage") { UnlockScreen(null, "Mot de passe incorrect.", false, null, { null }, {}, {}, inOnDevices = {}) }
		render("vague") { KeyScreen(inGlow = 0.35f) { HeroTitle("Déverrouillez\n", "votre ", "coffre.") } }
	}

	/*
		Mot de passe généré des cartes de saisie, à plusieurs longueurs : il
		reste sur une ligne, en caractères plus petits quand il s'allonge.
	*/
	@Test
	fun renderGeneratedPasswords()
	{
		val vDir   = File("build/previews").apply { mkdirs() }								// dossier des rendus
		val vChars = "aB3\$kP9#mQ2!xZ7&"															// caractères variés
		ImageComposeScene(380, 560) {
			KeePlusTheme {
				androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
					for (vLength in listOf(12, 20, 32, 64))
					{
						fr.maubin.keeplus.ui.components.GeneratedPassword("Mot de passe ($vLength)", vChars.repeat(5).take(vLength), vLength, {}, {})
					}
				}
			}
		}.use { vScene ->
			vScene.render()
			File(vDir, "mot-de-passe-genere.png").writeBytes(vScene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
		}
	}

	/*
		Réglages du coffre (emplacement choisi, suppression), avec un vrai
		coffre rangé hors de l'emplacement par défaut.
	*/
	@Test
	fun renderVaultSettings()
	{
		val vRoot       = kotlin.io.path.createTempDirectory("keeplus").toFile()					// dossier d'essai
		val vStore      = VaultStore(fr.maubin.keeplus.vault.VaultLocation(File(vRoot, "appli/coffre.kdbx"), File(vRoot, "appli/emplacement.txt")))	// coffre d'essai
		val vController = AppController(vStore, { null })											// appli
		runBlocking {
			vController.open(vController.create("Perso", "un mot de passe solide")!!)
			vStore.moveTo(File(vRoot, "Documents/KeePlus"))
		}
		val vShown      = AppController(vStore, { null })											// appli relancée : emplacement relu
		render("reglages-coffre") {
			androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) { VaultSettings(vShown) }
		}
	}

	/*
		Coffre de démonstration ouvert : liste seule, puis entrée choisie (fiche
		en plein écran sur téléphone, troisième colonne sur PC).
	*/
	@Test
	fun renderVault()
	{
		val vController = AppController(VaultStore(File("build/previews/absent.kdbx")), { null })	// appli sans coffre
		runBlocking { vController.openDemo() }
		val vOpened = vController.screen as AppScreen.Opened										// démonstration ouverte
		render("coffre") { VaultScreen(vController, vOpened.vault, true) }
		vController.selected = vOpened.vault.items().first { it.title == "Société Générale" }.id
		render("fiche") { VaultScreen(vController, vOpened.vault, true) }
		vController.startEdit(vController.selected!!)
		render("edition") { VaultScreen(vController, vOpened.vault, true) }
		vController.cancelEdit()
		vController.startNew()
		render("nouvelle") { VaultScreen(vController, vOpened.vault, true) }
		vController.cancelEdit()
		vController.showSettings = true
		render("reglages") { VaultScreen(vController, vOpened.vault, false) }
	}
}
