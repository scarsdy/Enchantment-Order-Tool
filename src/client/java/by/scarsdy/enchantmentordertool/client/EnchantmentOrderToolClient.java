package by.scarsdy.enchantmentordertool.client;

import by.scarsdy.enchantmentordertool.client.gui.AnvilOverlayRenderer;
import by.scarsdy.enchantmentordertool.client.gui.EnchantmentOrderScreen;
import by.scarsdy.enchantmentordertool.client.scanner.AnvilProgressTracker;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;

public class EnchantmentOrderToolClient implements ClientModInitializer {

  private static KeyMapping openPlannerKey;

  @Override
  public void onInitializeClient() {
    // Minecraft 26.4 / Fabric API 0.167.0+ KeyMappingContext API
    openPlannerKey =
        KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                "key.enchantment-order-tool.open",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_O,
                KeyMapping.Category.MISC),
            KeyMappingContext.IN_GAME);

    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      AnvilProgressTracker.tick(client);
      while (openPlannerKey.consumeClick()) {
        if (client.gui.screen() == null) {
          client.gui.setScreen(new EnchantmentOrderScreen(null));
        }
      }
    });

    // Add a compact "Order" button right next to the vanilla Anvil GUI
    ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
      if (screen instanceof AnvilScreen anvilScreen) {
        int guiLeft = (scaledWidth - 176) / 2;
        int guiTop = (scaledHeight - 166) / 2;
        Button btn =
            Button.builder(
                    Component.translatable("gui.enchantment-order-tool.anvil_button"),
                    b -> Minecraft.getInstance().gui.setScreen(new EnchantmentOrderScreen(screen)))
                .bounds(guiLeft + 180, guiTop + 4, 48, 20)
                .tooltip(
                    Tooltip.create(
                        Component.translatable("gui.enchantment-order-tool.anvil_button_tooltip")))
                .build();
        Screens.getWidgets(screen).add(btn);

        ScreenEvents.afterExtract(screen)
            .register((scr, graphics) -> AnvilOverlayRenderer.render(anvilScreen, graphics));
      }
    });
  }
}
