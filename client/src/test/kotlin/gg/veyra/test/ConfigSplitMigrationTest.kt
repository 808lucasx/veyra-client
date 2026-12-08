package gg.veyra.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.polyfrost.oneconfig.api.config.v1.ConfigManager
import gg.veyra.VeyraConstants
import gg.veyra.client.MainMenuChoice
import gg.veyra.client.MainMenuFpsLimitMode
import gg.veyra.client.VeyraCosmeticsConfig
import gg.veyra.client.VeyraLobbyConfig
import gg.veyra.client.VeyraMainMenuConfig
import gg.veyra.client.lobby.LobbyTime
import gg.veyra.client.pets.PetPlay
import java.nio.file.Files

class ConfigSplitMigrationTest {

    private companion object {
        val LEGACY_CONFIG = """
            {
                "useVanillaMainMenu": true,
                "hideMainMenuSocial": true,
                "hideMainMenuQuickplay": true,
                "mainMenuFpsLimitMode": {
                    "class": "gg.veyra.client.MainMenuFpsLimitMode",
                    "value": "CUSTOM"
                },
                "lobbyTime": "not a time at all",
                "mainMenuFpsLimit": 120,
                "panoramaInAllMenus": false,
                "customPanorama": false,
                "hideHeadCosmeticsWithHelmet": true,
                "hideFeetCosmeticsWithBoots": false,
                "petInteractions": false,
                "showChatEmoji": false
            }
        """.trimIndent()

        @JvmStatic
        @BeforeAll
        fun migrate() {
            val folder = ConfigManager.active().folder
            Files.createDirectories(folder)
            Files.write(folder.resolve("${VeyraConstants.ID}.json"), LEGACY_CONFIG.toByteArray())
            Files.deleteIfExists(folder.resolve("${VeyraConstants.ID}-mainmenu.json"))
            Files.deleteIfExists(folder.resolve("${VeyraConstants.ID}-cosmetics.json"))
            Files.deleteIfExists(folder.resolve("${VeyraConstants.ID}-lobby.json"))

            VeyraMainMenuConfig.preload()
            VeyraCosmeticsConfig.preload()
        }
    }

    @Test
    fun `main menu options are carried over`() {
        assertEquals(MainMenuChoice.LOBBY, VeyraMainMenuConfig.mainMenu)
        assertTrue(VeyraMainMenuConfig.hideMainMenuSocial)
        assertTrue(VeyraMainMenuConfig.hideMainMenuQuickplay)
        assertEquals(MainMenuFpsLimitMode.CUSTOM, VeyraMainMenuConfig.mainMenuFpsLimitMode)
        assertEquals(120, VeyraMainMenuConfig.mainMenuFpsLimit)
        assertFalse(VeyraMainMenuConfig.panoramaInAllMenus)
        assertFalse(VeyraMainMenuConfig.customPanorama)
    }

    @Test
    fun `cosmetics options are carried over`() {
        assertTrue(VeyraCosmeticsConfig.hideHeadCosmeticsWithHelmet)
        assertFalse(VeyraCosmeticsConfig.hideFeetCosmeticsWithBoots)
    }

    @Test
    fun `a turned off pet play switch becomes off`() {
        assertEquals(PetPlay.OFF, VeyraCosmeticsConfig.petPlay)
        assertTrue(VeyraCosmeticsConfig.migratedPetPlay)
    }

    @Test
    fun `options missing from the legacy config keep their default`() {
        assertFalse(VeyraMainMenuConfig.hideMainMenuRealms)
        assertFalse(VeyraMainMenuConfig.hideMainMenuModButtons)
    }

    /** One value the split config cannot read must not cost the options copied after it. */
    @Test
    fun `an unreadable value does not abort the rest of the migration`() {
        assertEquals(LobbyTime.CAPTURED, VeyraLobbyConfig.lobbyTime)
        assertFalse(VeyraMainMenuConfig.panoramaInAllMenus)
    }

    @Test
    fun `the migration only runs once`() {
        assertTrue(VeyraMainMenuConfig.migratedFromLegacyConfig)
        assertTrue(VeyraCosmeticsConfig.migratedFromLegacyConfig)

        val folder = ConfigManager.active().folder
        assertTrue(Files.exists(folder.resolve("${VeyraConstants.ID}-mainmenu.json")))
        assertTrue(Files.exists(folder.resolve("${VeyraConstants.ID}-cosmetics.json")))
    }
}
