package fr.maubin.patrimoineplus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import fr.maubin.patrimoineplus.data.MemorySyncStore
import fr.maubin.patrimoineplus.data.backup.BackupRepository
import fr.maubin.patrimoineplus.data.db.PatrimoineDatabase
import fr.maubin.patrimoineplus.data.link.WifiSyncer
import fr.maubin.patrimoineplus.data.sync.SyncHooks
import fr.maubin.patrimoineplus.ui.components.BorderedCard
import fr.maubin.patrimoineplus.ui.settings.WifiSyncSection
import fr.maubin.patrimoineplus.ui.settings.WifiSyncViewModel
import fr.maubin.patrimoineplus.ui.theme.PatrimoineTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals

/*
	Section « Synchronisation Wi-Fi » des réglages du téléphone (Robolectric) :
	PC appairés avec leur dernière synchronisation, réseau familial, bouton de
	scan. Capture `synchro-wifi.png`.
*/
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class WifiSyncSectionTest
{
	@get:Rule
	val fCompose = createComposeRule()												// interface testée

	private val fFile = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "appareils.json")	// appareils du téléphone

	/*
		Efface les appareils.
	*/
	@After
	fun clean()
	{
		fFile.delete()
	}

	/*
		Deux PC appairés (le salon à la demande seulement) et le Wi-Fi de la
		maison : interrupteur automatique et bouton « Synchroniser » de chaque
		PC, « Tout synchroniser » ; couper l'automatique du bureau.
	*/
	@Test
	fun section()
	{
		fFile.writeText("""{"pcs":[{"id":"pc-1","name":"PC du bureau","key":"x","port":47801,"lastSync":1792134000000},{"id":"pc-2","name":"PC du salon","key":"x","port":47801,"auto":false}],"home":[{"kind":"wifi","value":"Maison"}],"enabled":true}""")
		val vDb     = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PatrimoineDatabase::class.java).allowMainThreadQueries().build()	// base vide
		val vSyncer = WifiSyncer(ApplicationProvider.getApplicationContext(), BackupRepository(vDb, Clock.systemDefaultZone()), MemorySyncStore(), object : SyncHooks
		{
			override suspend fun beforeImport(): Boolean = true
			override suspend fun afterImport() {}
		}, Clock.systemDefaultZone())																// synchronisation Wi-Fi
		fCompose.setContent { PatrimoineTheme(inDarkTheme = false) { Column { BorderedCard { WifiSyncSection(WifiSyncViewModel(vSyncer)) } } } }
		fCompose.waitForIdle()
		fCompose.onNodeWithText("PC du salon").assertExists()
		fCompose.onNodeWithText("Scanner le QR code du PC").assertExists()
		fCompose.onNodeWithText("Wi-Fi « Maison »").assertExists()
		fCompose.onNodeWithText("Tout synchroniser").assertExists()
		fCompose.onNodeWithContentDescription("Synchroniser avec PC du salon").assertExists()
		fCompose.onNodeWithText("à la demande", substring = true).assertExists()
		fCompose.onNodeWithContentDescription("Synchronisation automatique avec PC du salon").assertIsOff()
		fCompose.onNodeWithContentDescription("Synchronisation automatique avec PC du bureau").assertIsOn().performClick()
		fCompose.waitForIdle()
		assertEquals(listOf(false, false), vSyncer.peers.value.pcs.map { it.auto })
		fCompose.onNodeWithContentDescription("Synchronisation automatique avec PC du bureau").performClick()
		fCompose.waitForIdle()
		fCompose.onRoot().captureRoboImage("build/outputs/roborazzi/synchro-wifi.png")
		vDb.close()
	}
}
