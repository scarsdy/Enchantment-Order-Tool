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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EnchantmentOrderToolClient implements ClientModInitializer {

  private static final int ANVIL_GUI_WIDTH = 176;
  private static final int ANVIL_GUI_HEIGHT = 166;
  private static final int ORDER_BUTTON_WIDTH = 48;
  private static final int ORDER_BUTTON_HEIGHT = 20;
  public static final String MOD_ID = "enchantment-order-tool";
  public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

  private static KeyMapping openPlannerKey;
  private static final KeyMapping.Category PLANNER_CATEGORY =
      KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

  @Override
  public void onInitializeClient() {
    openPlannerKey =
        KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                "key.enchantment-order-tool.open",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_O,
                PLANNER_CATEGORY),
            KeyMappingContext.IN_GAME);

    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      AnvilProgressTracker.tick(client);
      while (openPlannerKey.consumeClick()) {
        if (client.gui.screen() == null) {
          client.gui.setScreen(new EnchantmentOrderScreen(null));
        }
      }
    });

    ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
      if (screen instanceof AnvilScreen anvilScreen) {
        int guiLeft = (scaledWidth - ANVIL_GUI_WIDTH) / 2;
        int guiTop = (scaledHeight - ANVIL_GUI_HEIGHT) / 2;
        int buttonX = guiLeft + ANVIL_GUI_WIDTH + 4;
        if (buttonX + ORDER_BUTTON_WIDTH > scaledWidth - 4) {
          buttonX = Math.max(4, guiLeft - ORDER_BUTTON_WIDTH - 4);
        }
        Button btn =
            Button.builder(
                    Component.translatable("gui.enchantment-order-tool.anvil_button"),
                    b -> client.gui.setScreen(new EnchantmentOrderScreen(screen)))
                .bounds(buttonX, guiTop + 4, ORDER_BUTTON_WIDTH, ORDER_BUTTON_HEIGHT)
                .tooltip(
                    Tooltip.create(
                        Component.translatable("gui.enchantment-order-tool.anvil_button_tooltip")))
                .build();
        Screens.getWidgets(screen).add(btn);

        ScreenEvents.afterExtract(screen)
            .register((scr, graphics) -> AnvilOverlayRenderer.render(anvilScreen, graphics));
      }
    });

    LOGGER.info("Enchantment Order Tool initialized.");
  }
}
