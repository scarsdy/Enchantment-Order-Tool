package by.scarsdy.enchantmentordertool;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EnchantmentOrderTool implements ModInitializer {
  public static final String MOD_ID = "enchantment-order-tool";
  public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

  @Override
  public void onInitialize() {
    // All logic runs client-side; this entrypoint stays lightweight for compatibility
    // with the existing fabric.mod.json splitEnvironmentSourceSets layout.
    LOGGER.info("Enchantment Order Tool initialized.");
  }
}
