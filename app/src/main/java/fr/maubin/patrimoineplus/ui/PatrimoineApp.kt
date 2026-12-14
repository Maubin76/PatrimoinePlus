package fr.maubin.patrimoineplus.ui

import androidx.activity.compose.BackHandler
import fr.maubin.patrimoineplus.ui.entry.TransactionSheet
import fr.maubin.patrimoineplus.ui.entry.EntryViewModel
import fr.maubin.patrimoineplus.ui.entry.EntryForm
import fr.maubin.patrimoineplus.ui.navigation.AccountRoute
import fr.maubin.patrimoineplus.ui.account.AccountDetailScreen
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import fr.maubin.patrimoineplus.ui.accounts.AccountsScreen
import fr.maubin.patrimoineplus.ui.categories.CategoriesScreen
import fr.maubin.patrimoineplus.ui.components.LocalAmountsHidden
import fr.maubin.patrimoineplus.ui.home.HomeScreen
import fr.maubin.patrimoineplus.ui.onboarding.OnboardingScreen
import fr.maubin.patrimoineplus.ui.onboarding.OnboardingViewModel
import fr.maubin.patrimoineplus.ui.navigation.MainRoute
import fr.maubin.patrimoineplus.ui.navigation.TopLevelDestination
import fr.maubin.patrimoineplus.BuildConfig
import fr.maubin.patrimoineplus.ui.settings.DemoActions
import fr.maubin.patrimoineplus.ui.settings.DemoViewModel
import fr.maubin.patrimoineplus.ui.settings.SettingsScreen
import fr.maubin.patrimoineplus.ui.settings.rememberSafetyActions
import fr.maubin.patrimoineplus.ui.shell.AppFrame
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import fr.maubin.patrimoineplus.domain.model.Frequency
import fr.maubin.patrimoineplus.ui.components.LocalProportionStyle
import fr.maubin.patrimoineplus.ui.components.ProportionStyle
import fr.maubin.patrimoineplus.ui.profiles.ProfilesViewModel
import fr.maubin.patrimoineplus.ui.shell.LocalViewChip
import fr.maubin.patrimoineplus.ui.shell.ViewChip
import fr.maubin.patrimoineplus.ui.settings.ProfilesActions
import fr.maubin.patrimoineplus.ui.settings.ThemesActions
import fr.maubin.patrimoineplus.ui.update.UpdateViewModel
import fr.maubin.patrimoineplus.ui.update.UpdatePrompt
import fr.maubin.patrimoineplus.ui.settings.UpdatesActions
import fr.maubin.patrimoineplus.ui.components.LocalProfiles
import fr.maubin.patrimoineplus.ui.settings.SyncVersionDialog
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import fr.maubin.patrimoineplus.ui.settings.NetworkDiagnosticEntry
import fr.maubin.patrimoineplus.ui.settings.WifiSyncSection
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import fr.maubin.patrimoineplus.ui.components.BackdropSettings
import fr.maubin.patrimoineplus.domain.calc.sortedByName

private const val kSlideMillis = 260									// entrée et sortie de la vue d'un compte

private val kPageSpring = spring<Float>(									// défilement vers un onglet touché
	dampingRatio = Spring.DampingRatioNoBouncy,
	stiffness    = Spring.StiffnessMediumLow
)

/*
	Coque de l'application : mode discret partagé et graphe de navigation
	(écran principal à onglets, vue d'un compte qui glisse par-dessus), et
	fenêtre de mise à jour quand une nouvelle version est publiée.
	inAppViewModel : état partagé (mode discret, apparence)
	inUpdates      : mises à jour (vérification au lancement, fenêtre)
*/
@Composable
fun PatrimoineApp(
	inAppViewModel : AppViewModel = hiltViewModel(),
	inUpdates      : UpdateViewModel = hiltViewModel()
)
{
	val vNavController = rememberNavController()							// contrôleur de navigation
	val vHidden        by inAppViewModel.amountsHidden.collectAsStateWithLifecycle()	// mode discret
	val vPies          by inAppViewModel.pieCharts.collectAsStateWithLifecycle()		// répartitions en cercle

	val vFamily        by hiltViewModel<ProfilesViewModel>().view.collectAsStateWithLifecycle()	// profils de la famille (titulaire des comptes)
	CompositionLocalProvider(LocalAmountsHidden provides vHidden, LocalProportionStyle provides ProportionStyle(vPies, inAppViewModel::setPieChart), LocalProfiles provides vFamily.profiles) {
		NavHost(
			navController      = vNavController,
			startDestination   = MainRoute,
			enterTransition    = { slideInHorizontally(tween(kSlideMillis)) { it / 6 } + fadeIn(tween(kSlideMillis)) },
			exitTransition     = { fadeOut(tween(kSlideMillis)) },
			popEnterTransition = { fadeIn(tween(kSlideMillis)) },
			popExitTransition  = { slideOutHorizontally(tween(kSlideMillis)) { it / 6 } + fadeOut(tween(kSlideMillis)) }
		) {
			composable<MainRoute> {
				MainOrOnboarding(inAppViewModel, inUpdates, inOnOpenAccount = { inId -> vNavController.navigate(AccountRoute(inId)) })
			}
			composable<AccountRoute> {
				AccountDetailScreen(
					inOnBack         = { vNavController.popBackStack(MainRoute, inclusive = false) },
					inOnToggleHidden = inAppViewModel::toggleAmountsHidden
				)
			}
		}
		val vContext = LocalContext.current													// messages de la recherche de mise à jour
		SyncVersionDialog(inOnCheck = { inUpdates.checkNow { inMessage -> Toast.makeText(vContext, inMessage, Toast.LENGTH_LONG).show() } })
		UpdatePrompt(inUpdates)
	}
}

/*
	Assistant du premier lancement s'il est dû, écran principal sinon ; fond
	vide le temps de lire la base, pour éviter un clignotement.
	inAppViewModel  : état partagé (mode discret, apparence)
	inUpdates       : mises à jour (réglages)
	inOnOpenAccount : ouvre la vue d'un compte
	inOnboarding    : ViewModel de l'assistant
*/
@Composable
private fun MainOrOnboarding(
	inAppViewModel  : AppViewModel,
	inUpdates       : UpdateViewModel,
	inOnOpenAccount : (String) -> Unit,
	inOnboarding    : OnboardingViewModel = hiltViewModel()
)
{
	val vNeeds by inOnboarding.needsOnboarding.collectAsStateWithLifecycle()	// assistant à afficher
	when (vNeeds)
	{
		true  -> OnboardingScreen(
			inProposals     = inOnboarding.proposals,
			inCategoryNames = inOnboarding.categoryNames,
			inOnFinish      = inOnboarding::finish,
			inOnSkip        = inOnboarding::skip
		)
		false -> MainTabs(inAppViewModel, inUpdates, inOnOpenAccount)
		null  -> Box(Modifier.fillMaxSize())
	}
}

/*
	Écran principal : les quatre onglets côte à côte dans un pager horizontal.
	On passe de l'un à l'autre en glissant ou en touchant la pilule, qui suit
	la position du pager au pixel près. Le retour système ramène à l'Accueil.
	Le bouton « + » ouvre la saisie d'une opération.
	inAppViewModel  : état partagé (mode discret, apparence)
	inUpdates       : mises à jour (réglages)
	inOnOpenAccount : ouvre la vue d'un compte
	inEntry         : ViewModel de la saisie
*/
@Composable
private fun MainTabs(
	inAppViewModel  : AppViewModel,
	inUpdates       : UpdateViewModel,
	inOnOpenAccount : (String) -> Unit,
	inEntry         : EntryViewModel = hiltViewModel()
)
{
	val vPager     = rememberPagerState { TopLevelDestination.entries.size }	// position des pages
	val vScope     = rememberCoroutineScope()									// portée des défilements
	val vHaptics   = LocalHapticFeedback.current								// retour haptique
	val vSnackbar  = remember { SnackbarHostState() }						// messages éphémères
	val vHidden    by inAppViewModel.amountsHidden.collectAsStateWithLifecycle()	// mode discret
	val vThemeMode by inAppViewModel.themeMode.collectAsStateWithLifecycle()	// apparence choisie
	val vColors    by inAppViewModel.colorTheme.collectAsStateWithLifecycle()	// thème de couleurs
	val vGlass     by inAppViewModel.glassEffect.collectAsStateWithLifecycle()	// effet verre
	val vProfiles  = hiltViewModel<ProfilesViewModel>()							// profils et vue affichée
	val vView      by vProfiles.view.collectAsStateWithLifecycle()				// vue affichée
	val vProfError by vProfiles.error.collectAsStateWithLifecycle()				// dernier refus sur les profils
	val vPending   by vProfiles.pending.collectAsStateWithLifecycle()			// retrait de profil à confirmer
	val vThemes    by inAppViewModel.themes.collectAsStateWithLifecycle()		// thèmes créés
	val vCustom    by inAppViewModel.customTheme.collectAsStateWithLifecycle()	// thème personnalisé choisi
	val vChecking  by inUpdates.enabled.collectAsStateWithLifecycle()			// vérification des mises à jour au lancement
	val vToggle    = inAppViewModel::toggleAmountsHidden					// bascule du mode discret
	val vData      by inEntry.data.collectAsStateWithLifecycle()			// données de saisie
	var vEntry     by remember { mutableStateOf<EntryForm?>(null) }		// saisie ouverte
	val vOpen      = { inDestination: TopLevelDestination ->				// défile vers un onglet
		vScope.launch { vPager.animateScrollToPage(inDestination.ordinal, animationSpec = kPageSpring) }
		Unit
	}

	LaunchedEffect(vPager) {
		snapshotFlow { vPager.settledPage }.drop(1).collect {
			vHaptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
		}
	}
	BackHandler(enabled = vPager.currentPage != TopLevelDestination.Home.ordinal) {
		vOpen(TopLevelDestination.Home)
	}

	CompositionLocalProvider(LocalViewChip provides { ViewChip(vView.profiles.sortedByName { it.name }, vView.profile, vProfiles::setView) }) {
	AppFrame(
		inPosition = { pagerPosition(vPager) },
		inSelected = TopLevelDestination.entries[vPager.currentPage],
		inOnSelect = vOpen,
		inSnackbar = vSnackbar,
		inOnEntry  = { vEntry = inEntry.newForm() }
	) {
		HorizontalPager(
			state                   = vPager,
			beyondViewportPageCount = TopLevelDestination.entries.size - 1,			// les quatre onglets restent composés : un glissement ne construit jamais d'écran en route
			key                     = { inPage -> TopLevelDestination.entries[inPage].name }
		) { inPage ->
			when (TopLevelDestination.entries[inPage])
			{
				TopLevelDestination.Home       -> HomeScreen(
					inOnToggleHidden   = vToggle,
					inOnManageAccounts = { vOpen(TopLevelDestination.Accounts) }
				)
				TopLevelDestination.Accounts   -> AccountsScreen(vToggle, inOnOpenAccount)
				TopLevelDestination.Categories -> CategoriesScreen()
				TopLevelDestination.Settings   -> SettingsScreen(
					inThemeMode   = vThemeMode,
					inOnThemeMode = inAppViewModel::setThemeMode,
					inHidden      = vHidden,
					inOnHidden    = inAppViewModel::setAmountsHidden,
					inSafety      = rememberSafetyActions(vSnackbar),
					inDemo        = demoActions(vSnackbar),
					inColorTheme  = vColors,
					inOnColorTheme = inAppViewModel::setColorTheme,
					inGlass        = vGlass,
					inOnGlass      = inAppViewModel::setGlassEffect,
					inProfiles     = ProfilesActions(vView.profiles, vProfError, vProfiles::add, vProfiles::rename, vProfiles::askRemove, vPending, vProfiles::confirmRemove, vProfiles::cancelRemove),
					inThemes       = ThemesActions(vThemes, vCustom, inAppViewModel::setCustomTheme, inAppViewModel::saveTheme, inAppViewModel::deleteTheme),
					inBackdrop     = { BackdropChooser(inAppViewModel, vSnackbar) },
					inUpdates      = UpdatesActions(vChecking, inUpdates.version, inUpdates::setEnabled) {
						inUpdates.checkNow { inMessage -> vScope.launch { vSnackbar.showSnackbar(inMessage) } }
					},
					inDiagnostic   = { WifiSyncSection(); NetworkDiagnosticEntry() }
				)
			}
		}
	}
	}

	vEntry?.let { inForm ->
		var vRepeat by remember(inForm) { mutableStateOf<Frequency?>(null) }		// répétition demandée
		TransactionSheet(
			inInitial     = inForm,
			inData        = vData.let { inEntry.dataFor(inForm) },	// relu à chaque changement des données
			inSuggestions = inEntry::suggestions,
			inOnSave      = { inSaved, inOnErrors -> inEntry.save(inSaved, { if (it.isEmpty) vEntry = null else inOnErrors(it) }, vRepeat) },
			inOnDelete    = { vEntry = null },
			inOnDismiss   = { vEntry = null },
			inOnRepeat    = { vRepeat = it }
		)
	}
}

/*
	Position continue du pager : numéro de page plus fraction du défilement
	en cours (1,5 = à mi-chemin entre les pages 1 et 2).
	inPager : état du pager
*/
private fun pagerPosition(inPager: PagerState): Float =
	inPager.currentPage + inPager.currentPageOffsetFraction

/*
	Actions de démonstration, en version debug seulement ; null en release.
	inSnackbar : hôte où confirmer l'action
*/
@Composable
private fun demoActions(inSnackbar: SnackbarHostState): DemoActions?
{
	if (!BuildConfig.DEBUG)
	{
		return null
	}
	val vDemo  = hiltViewModel<DemoViewModel>()								// actions de démo
	val vScope = rememberCoroutineScope()										// portée des messages
	return DemoActions(
		onLoad  = { vDemo.loadDemo { vScope.launch { inSnackbar.showSnackbar("Données de démonstration chargées.") } } },
		onClear = { vDemo.clearAll { vScope.launch { inSnackbar.showSnackbar("Toutes les données ont été effacées.") } } }
	)
}

/*
	Réglage du fond du téléphone : teintes, couleur libre, photo choisie dans
	la galerie (sélecteur de photos d'Android, sans autorisation à donner),
	flou et voile.
	inAppViewModel : état partagé (fond choisi)
	inSnackbar     : messages éphémères (photo illisible)
*/
@Composable
private fun BackdropChooser(
	inAppViewModel : AppViewModel,
	inSnackbar     : SnackbarHostState
)
{
	val vCode   by inAppViewModel.background.collectAsStateWithLifecycle()				// fond choisi
	val vBlur   by inAppViewModel.backgroundBlur.collectAsStateWithLifecycle()			// flou
	val vVeil   by inAppViewModel.backgroundVeil.collectAsStateWithLifecycle()			// voile
	val vScope  = rememberCoroutineScope()													// portée des messages
	val vPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { inUri ->
		inUri?.let { inAppViewModel.setBackgroundPhoto(it) { vScope.launch { inSnackbar.showSnackbar("Image illisible : choisissez une autre photo.") } } }
	}																						// sélecteur de photos
	BackdropSettings(
		inCode          = vCode,
		inBlur          = vBlur,
		inVeil          = vVeil,
		inOnColor       = inAppViewModel::setBackgroundColor,
		inOnPickPhoto   = { vPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
		inOnRemovePhoto = inAppViewModel::removeBackgroundPhoto,
		inOnBlur        = inAppViewModel::setBackgroundBlur,
		inOnVeil        = inAppViewModel::setBackgroundVeil
	)
}
