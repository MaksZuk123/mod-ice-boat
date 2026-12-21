package com.iceboatbot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class IceBoatBotClient implements ClientModInitializer {
	public static KeyBinding openKey;

	@Override
	public void onInitializeClient() {
		openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.iceboatbot.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.iceboatbot"));

		// na początku ticka - zanim gra przetworzy wejście gracza w tym ticku
		ClientTickEvents.START_CLIENT_TICK.register(BotController::tick);

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openKey.wasPressed()) {
				if (mc.player != null && mc.currentScreen == null) {
					mc.setScreen(new BotScreen());
				}
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> BotController.onDisconnect());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BotController.shutdown());
	}
}
