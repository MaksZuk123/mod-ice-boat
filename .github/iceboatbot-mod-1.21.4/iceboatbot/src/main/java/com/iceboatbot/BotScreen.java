package com.iceboatbot;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Panel otwierany klawiszem Y: Start / Stop + agresywność + czyszczenie pamięci trasy. */
public class BotScreen extends Screen {
	public BotScreen() {
		super(Text.literal("Ice Boat Bot"));
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		int y = this.height / 2 - 30;

		this.addDrawableChild(ButtonWidget.builder(Text.literal("START"), b -> {
			BotController.start();
			this.close();
		}).dimensions(cx - 102, y, 100, 20).build());

		this.addDrawableChild(ButtonWidget.builder(Text.literal("STOP"), b -> BotController.stop())
			.dimensions(cx + 2, y, 100, 20).build());

		this.addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> BotController.changeAggressiveness(-0.1))
			.dimensions(cx - 102, y + 30, 20, 20).build());
		this.addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> BotController.changeAggressiveness(0.1))
			.dimensions(cx + 82, y + 30, 20, 20).build());

		this.addDrawableChild(ButtonWidget.builder(Text.literal("Wyczyść pamięć trasy"), b -> BotController.clearMemory())
			.dimensions(cx - 102, y + 60, 204, 20).build());
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		int cx = this.width / 2;
		int y = this.height / 2 - 30;
		ctx.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, y - 30, 0xFFFFFF);
		ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Status: " + BotController.getStatus()), cx, y - 14, 0xA0E0FF);
		ctx.drawCenteredTextWithShadow(this.textRenderer,
			Text.literal(String.format("Agresywność: %.1f", BotController.getAggressiveness())), cx, y + 36, 0xFFFFFF);
		ctx.drawCenteredTextWithShadow(this.textRenderer,
			Text.literal("Znane pola lodu: " + BotController.knownCells()), cx, y + 88, 0xAAAAAA);
		ctx.drawCenteredTextWithShadow(this.textRenderer,
			Text.literal("START można kliknąć wcześniej - bot ruszy dopiero, gdy będziesz w łódce."), cx, y + 102, 0xAAAAAA);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (IceBoatBotClient.openKey != null && IceBoatBotClient.openKey.matchesKey(keyCode, scanCode)) {
			this.close();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
