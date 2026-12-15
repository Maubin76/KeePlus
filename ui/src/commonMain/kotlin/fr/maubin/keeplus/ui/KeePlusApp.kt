package fr.maubin.keeplus.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import fr.maubin.keeplus.ui.components.LocalTextured
import fr.maubin.keeplus.ui.components.keeTexture
import fr.maubin.keeplus.ui.screens.BiometricOfferDialog
import fr.maubin.keeplus.ui.screens.CreateScreen
import fr.maubin.keeplus.ui.screens.UnlockScreen
import fr.maubin.keeplus.ui.screens.VaultScreen
import fr.maubin.keeplus.ui.screens.WelcomeScreen
import fr.maubin.keeplus.ui.screens.mistTop
import fr.maubin.keeplus.ui.theme.KeePlusTheme
import fr.maubin.keeplus.ui.update.UpdateDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
	Interface de KeePlus, commune à Android et au PC : enchaînement des
	écrans selon l'état de l'appli, en fondu. Chaque geste (toucher, souris,
	clavier) repousse le verrouillage automatique, vérifié chaque seconde.
	À l'ouverture du coffre, les coffres d'autres appareils en attente sont
	fusionnés, puis une nouvelle version de l'appli est cherchée (une fois).
	inController : état de l'appli
	inSettings   : réglages propres à la plateforme, ajoutés à la page Réglages ; null sans
	inDevices    : écran des appareils (synchronisation), propre à la plateforme ; null sans.
	               Il s'ouvre aussi depuis l'accueil (un appareil sans coffre
	               reçoit celui d'un autre appareil appairé, sans en créer un)
	               et depuis le déverrouillage (synchronisation sans ouvrir le coffre).
*/
@Composable
fun KeePlusApp(
	inController : AppController,
	inSettings   : (@Composable ColumnScope.() -> Unit)? = null,
	inDevices    : (@Composable () -> Unit)?             = null
)
{
	val vScope = rememberCoroutineScope()													// opérations lancées par les écrans
	LaunchedEffect(inController) {
		while (true)
		{
			delay(1000)
			inController.checkAutoLock()
		}
	}
	val vOpened = inController.screen is AppScreen.Opened										// coffre ouvert
	LaunchedEffect(vOpened) {
		if (!vOpened) return@LaunchedEffect
		inController.mergePending()
		inController.updates?.checkAtLaunch()
	}
	KeePlusTheme {
		Box(
			Modifier
				.fillMaxSize()
				.pointerInput(inController) {
					awaitPointerEventScope {
						while (true)
						{
							awaitPointerEvent(PointerEventPass.Initial)
							inController.touch()
						}
					}
				}
				.onPreviewKeyEvent { inController.touch(); false }
		) {
			Crossfade(inController.screen, animationSpec = tween(220), label = "écran") { vScreen ->
				when (vScreen)
				{
					AppScreen.Welcome -> Crossfade(inDevices?.takeIf { inController.showDevices }, animationSpec = tween(220), label = "accueil") { vDevices ->
						if (vDevices != null) DevicesPage(vDevices)
						else WelcomeScreen(
							inError     = inController.error,
							inBusy      = inController.busy,
							inOnCreate  = inController::startCreate,
							inOnImport  = { vScope.launch { inController.startImport() } },
							inOnDemo    = { vScope.launch { inController.openDemo() } },
							inFolder    = inController.vaultFolder.takeIf { inController.vaultMovable },
							inOnFolder  = { vScope.launch { inController.chooseVaultFolder()?.let(inController::announce) } },
							inOnDevices = inDevices?.let { { inController.clearError(); inController.showDevices = true } }
						)
					}
					AppScreen.Create -> CreateScreen(
						inError    = inController.error,
						inBusy     = inController.busy,
						inOnBack   = inController::back,
						inOnCreate = inController::create,
						inOnDone   = inController::open
					)
					is AppScreen.Import -> UnlockScreen(
						inFileName = vScreen.file.name,
						inError    = inController.error,
						inBusy     = inController.busy,
						inOnBack   = inController::back,
						inOnUnlock = inController::import,
						inOnTyping = inController::clearError,
						inOnDone   = inController::open
					)
					AppScreen.Locked -> Crossfade(inDevices?.takeIf { inController.showDevices }, animationSpec = tween(220), label = "verrouillé") { vDevices ->
						if (vDevices != null) DevicesPage(vDevices)
						else UnlockScreen(
							inFileName  = null,
							inError     = inController.error,
							inBusy      = inController.busy,
							inOnBack    = null,
							inOnUnlock  = inController::unlock,
							inOnTyping  = inController::clearError,
							inOnDone    = inController::open,
							inOnDemo    = { vScope.launch { inController.openDemo() } },
							inOnFinger  = if (inController.biometricReady) inController::unlockWithBiometric else null,
							inReady     = !inController.introPlaying,
							inOnDevices = inDevices?.let { { inController.clearError(); inController.showDevices = true } }
						)
					}
					is AppScreen.Opened -> VaultScreen(inController, vScreen.vault, vScreen.demo, inDevices, inSettings)
				}
			}
			if (vOpened && !inController.introPlaying && !inController.offerBiometric) inController.updates?.let { UpdateDialog(it) }
			if (inController.offerBiometric && inController.screen is AppScreen.Opened)
			{
				BiometricOfferDialog(
					inOnAnswer = { vAccept -> vScope.launch { inController.answerBiometricOffer(vAccept) } }
				)
			}
		}
	}
}

/*
	Page des appareils ouverte hors du coffre (accueil sans coffre, ou coffre
	verrouillé), en pleine fenêtre, sur le fond des pages : largeur limitée et
	centrée sur PC.
	inDevices : écran des appareils de la plateforme
*/
@Composable
private fun DevicesPage(inDevices: @Composable () -> Unit)
{
	Box(Modifier.fillMaxSize().background(mistTop()).keeTexture(), contentAlignment = Alignment.TopCenter) {
		CompositionLocalProvider(LocalTextured provides true) {
			Box(Modifier.widthIn(max = 720.dp).fillMaxHeight()) { inDevices() }
		}
	}
}
