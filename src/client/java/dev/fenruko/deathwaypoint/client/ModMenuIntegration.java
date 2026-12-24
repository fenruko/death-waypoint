package dev.fenruko.deathwaypoint.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu integration: adds the "config" (gear) button that opens
 * {@link ConfigScreen}. Only ever loaded when Mod Menu is installed.
 */
public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<ConfigScreen> getModConfigScreenFactory() {
		return ConfigScreen::new;
	}
}
