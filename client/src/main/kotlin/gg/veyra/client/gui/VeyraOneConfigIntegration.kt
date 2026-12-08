@file:OptIn(ExperimentalOneConfigUiApi::class, ExperimentalDesignUiApi::class)

package gg.veyra.client.gui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import net.minecraft.client.gui.screens.TitleScreen
import org.polyfrost.oneconfig.api.ui.v1.ChangelogSources
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import org.polyfrost.oneconfig.api.ui.v1.ModCardIcons
import org.polyfrost.oneconfig.api.ui.v1.ModSortModes
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI
import org.polyfrost.design.ui.components.ProvidePopupSounds
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPage
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages
import org.polyfrost.oneconfig.api.ui.v1.page.PageGroup
import org.polyfrost.oneconfig.api.ui.v1.page.PageText
import org.polyfrost.design.ui.theme.PolyTheme
import org.polyfrost.oneconfig.internal.ui.screens.ModConfig
import gg.veyra.VeyraConstants
import gg.veyra.client.VeyraConfig
import gg.veyra.client.features.DefaultModOrder
import gg.veyra.client.gui.lobbyshell.LobbyPage
import gg.veyra.client.gui.screens.settings.SettingsMemory
import gg.veyra.client.utils.ClientPlatform

object VeyraOneConfigIntegration {
    private const val MODS_PAGE = "oneconfig:mods"
    private const val BRAND_LOGO = "assets/veyra/brand/veyra.svg"
    private const val BRAND_ICON = "/assets/veyra/mainmenu/logo.svg"
    private const val MOD_ICONS = "assets/veyra/modicons/"
    private const val ONECLIENT_GROUP_ORDER = 150

    private val modIcons = setOf(
        "betterhurtcam", "betternightvision", "betterscreens", "blur", "confirmdisconnect", "countdown", "crosshairtweaks",
        "custom-block-highlight", "droppeditemtweaks", "fastquit", "fovchanger", "freelook", "gammautils", "hotwire",
        "itemphysiclite", "lambdynlights", "lootbeams", "mountopacity", "numericalenchantments", "overlaytweaks", "polydium",
        "rendertweaks", "sciophobia", "scrolltweaks", "shaketweaks", "shieldstatus", "simplenickhider", "smoothskies", "tipper",
        "tooltipscroll", "waveycapes", "zoomify",
    )

    private val wardrobePage = object : OneConfigPage(
        "veyra:wardrobe",
        PageText.translatable("veyra.page.wardrobe", "Wardrobe"),
        "assets/veyra/ico/stars.svg",
        PageGroup.PERSONALIZATION,
    ) {
        override val order: Int get() = 150

        @Composable
        override fun Content() = ProvidePopupSounds(false) { VeyraCosmeticsScreen() }
    }

    private val oneClientGroup = PageGroup.create(
        "veyra:oneclient",
        PageText.translatable("veyra.pagegroup.oneclient", "Veyra"),
        ONECLIENT_GROUP_ORDER,
    )

    private val sectionShown by lazy { mutableStateOf(VeyraConfig.oneConfigSection) }

    fun showSection(shown: Boolean) {
        sectionShown.value = shown
    }

    private class VeyraPageSpec(val slug: String, val file: String, val title: String, val icon: String)

    private class VeyraConfigPage(spec: VeyraPageSpec, override val order: Int, group: PageGroup) : OneConfigPage(
        "veyra:oneclient/${spec.slug}",
        PageText.translatable("veyra.page.oneclient.${spec.slug}", spec.title),
        spec.icon,
        group,
    ) {
        private val configId = "${VeyraConstants.ID}${spec.file}.json"

        override val showInSidebar: Boolean get() = sectionShown.value

        @Composable
        override fun Content() = ModConfig(configId)
    }

    private val oneClientPages: List<OneConfigPage> = listOf(
        VeyraPageSpec("general", "", "General", "settings"),
        VeyraPageSpec("cosmetics", "-cosmetics", "Cosmetics", "assets/veyra/ico/stars.svg"),
        VeyraPageSpec("lobby", "-lobby", "Lobby", SOCIAL_ASSETS + "minecraft-block.svg"),
        VeyraPageSpec("mainmenu", "-mainmenu", "Main menu", "layers"),
        VeyraPageSpec("party", "-party", "Party", SOCIAL_ASSETS + "users-01.svg"),
        VeyraPageSpec("pause", "-pause", "Pause screen", SOCIAL_ASSETS + "pause-circle.svg"),
        VeyraPageSpec("screens", "-screens", "Screens", "cog"),
    ).mapIndexed { index, spec -> VeyraConfigPage(spec, index, oneClientGroup) }

    private val generalPage = oneClientPages.first()
    private val screensPage = oneClientPages.last()

    fun register() {
        if (OneConfigPages.byId(wardrobePage.id) == null) OneConfigPages.register(wardrobePage)
        oneClientPages.forEach { OneConfigPages.registerIfAbsent(it) }
        ModCardIcons.register { modId, defaultIcon -> modCardIcon(modId, defaultIcon) }
        ModSortModes.register(DefaultModOrder.recommendedMode)
        ChangelogSources.register(ModpackChangelog)
        PolyTheme.overrideLogo(BRAND_LOGO)
        // Newer than the OneConfig we compile against; it brands the HUD editor's centre mark
        runCatching {
            PolyTheme::class.java.getMethod("overrideBrandIcon", String::class.java).invoke(null, BRAND_ICON)
        }
    }

    @JvmStatic
    fun openCosmetics() = OneConfigUI.open(wardrobePage)

    fun openCosmeticsFromKeybind() {
        val screen = ClientPlatform.currentScreen()
        if (screen is VeyraLobbyScreen) {
            screen.showPage(LobbyPage.Wardrobe)
        } else if (screen == null || screen is TitleScreen || MainMenuReplacement.isMenu(screen)) {
            openCosmetics()
        }
    }

    @JvmStatic
    fun openMods() = OneConfigUI.open(MODS_PAGE)

    @JvmStatic
    fun openSettings() = OneConfigUI.open()

    @JvmStatic
    fun openVeyraSettings() = openReturning { OneConfigUI.open(generalPage) }

    @JvmStatic
    fun openScreensSettings() = openReturning { OneConfigUI.open(screensPage) }

    fun openSettingsReturning() = openReturning { OneConfigUI.open() }

    private fun openReturning(open: () -> Unit) {
        val host = ClientPlatform.currentScreen()?.takeUnless { OneConfigUI.isOneConfigScreen(it) }
        SettingsMemory.openReturningTo(host, open)
    }

    private fun modCardIcon(modId: String, defaultIcon: String?): String? {
        val id = when (val base = modId.replaceFirst(Regex("(v\\d+)?\\.(json|toml)$"), "")) {
            "fullbright", "polyfullbright" -> "gammautils"
            "legacy_waveycapes" -> "waveycapes"
            "tntcountdown" -> "countdown"
            "itemphysicliteconfig.mixins", "oitemphysic" -> "itemphysiclite"
            "hypixelautotip" -> "tipper"
            "lootbeams-oneconfig" -> "lootbeams"
            else -> base
        }
        if (id.startsWith("veyra")) return MOD_ICONS + "veyra.svg"
        return if (id in modIcons) "$MOD_ICONS$id.svg" else defaultIcon
    }
}
