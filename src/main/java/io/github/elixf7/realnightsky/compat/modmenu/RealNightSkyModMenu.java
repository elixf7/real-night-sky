package io.github.elixf7.realnightsky.compat.modmenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.elixf7.realnightsky.compat.yacl.RealNightSkyConfigScreen;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Mod Menu entrypoint (declared in fabric.mod.json; only called when Mod Menu is installed). Offers the settings
 * screen when YACL is installed too; otherwise Real Night Sky just has no settings button (the /nightsky commands still work).
 */
public final class RealNightSkyModMenu implements ModMenuApi {
	private static final String YACL_ID = "yet_another_config_lib_v3";

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		if (!FabricLoader.getInstance().isModLoaded(YACL_ID)) {
			return parent -> null;
		}
		return RealNightSkyConfigScreen::create;
	}
}
