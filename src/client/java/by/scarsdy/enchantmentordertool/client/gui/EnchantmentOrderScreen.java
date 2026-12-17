package by.scarsdy.enchantmentordertool.client.gui;

import by.scarsdy.enchantmentordertool.client.scanner.InventoryScanner;
import by.scarsdy.enchantmentordertool.client.state.PlannerState;
import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.EnchantDef;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.ItemDef;
import by.scarsdy.enchantmentordertool.optimizer.*;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Modern 3-column Obsidian Forge planner screen for Minecraft 26.4. Includes searchable lists with
 * real item icons, selected chips tray, interactive step cards, and native UI sounds.
 */
public class EnchantmentOrderScreen extends Screen {

  private final Screen parent;
  private final PlannerState state = PlannerState.get();

  // Layout metrics
  private int shellX, shellY, shellW, shellH;
  private int col1X, col1W; // Item list
  private int col2X, col2W; // Enchantment list + selected chips
  private int col3X, col3W; // Controls + optimal plan
  private int bodyTop, bodyBottom;

  // Custom button bounds
  private int closeX, closeY, closeW = 22, closeH = 20;
  private int modeSegX, modeSegY, modeSegW, modeSegH = 22;
  private int incompatX, incompatY, incompatW, toggleH = 19;
  private int manyX, manyY, manyW;
  private int clearX, clearY, clearW;
  private int calcX, calcY, calcW, calcH = 24;

  // Enchantment search filter (screen-local)
  private String enchantSearchQuery = "";

  // Scroll offsets
  private int itemScroll = 0;
  private int enchantScroll = 0;
  private int stepsScroll = 0;

  // Native text input widgets
  private EditBox itemSearchBox;
  private EditBox enchantSearchBox;

  // Cached item icons
  private final Map<String, ItemStack> iconCache = new HashMap<>();
  private ItemStack bookIconCache;

  // Tooltips
  private MergeStep hoveredStep = null;
  private String hoveredControlTooltip = null;
  private long controlHoverStartedAt;
  private int controlTooltipMouseX;
  private int controlTooltipMouseY;
  private int selectedScrollRows;

  // Scan button
  private int scanX, scanY, scanW = 52, scanH = 20;

  private record SelectedChip(String id, String text, int x, int y, int width, int row) {}

  public EnchantmentOrderScreen(Screen parent) {
    super(Component.translatable("gui.enchantment-order-tool.title"));
    this.parent = parent;
  }

  @Override
  protected void init() {
    super.init();

    shellW = Math.min(this.width - 20, 820);
    shellH = Math.min(this.height - 20, 460);
    shellX = (this.width - shellW) / 2;
    shellY = (this.height - shellH) / 2;

    int pad = 10;
    int innerW = shellW - pad * 4;
    col1W = (int) (innerW * 0.24);
    col2W = (int) (innerW * 0.38);
    col3W = innerW - col1W - col2W;

    col1X = shellX + pad;
    col2X = col1X + col1W + pad;
    col3X = col2X + col2W + pad;

    bodyTop = shellY + 42;
    bodyBottom = shellY + shellH - 10;

    closeX = shellX + shellW - 30;
    closeY = shellY + 10;

    scanX = closeX - scanW - 6;
    scanY = closeY;
    scanH = closeH;

    // Right-column controls
    int ctrlPad = 8;
    int ctrlW = col3W - ctrlPad * 2;
    modeSegX = col3X + ctrlPad;
    modeSegY = bodyTop + 22;
    modeSegW = ctrlW;

    int thirdW = (ctrlW - 8) / 3;
    incompatX = modeSegX;
    incompatY = modeSegY + 26;
    incompatW = thirdW;

    manyX = incompatX + thirdW + 4;
    manyY = incompatY;
    manyW = thirdW;

    clearX = manyX + thirdW + 4;
    clearY = incompatY;
    clearW = ctrlW - (thirdW * 2) - 8;

    calcX = modeSegX;
    calcY = incompatY + 23;
    calcW = ctrlW;
    // Search box: items
    itemSearchBox =
        new EditBox(
            this.font,
            col1X + 8,
            bodyTop + 22,
            col1W - 16,
            18,
            Component.translatable("gui.enchantment-order-tool.search_items"));
    itemSearchBox.setHint(Component.translatable("gui.enchantment-order-tool.search_items"));
    itemSearchBox.setValue(state.itemSearchQuery);
    itemSearchBox.setResponder(q -> {
      state.itemSearchQuery = q;
      itemScroll = 0;
    });
    this.addRenderableWidget(itemSearchBox);

    // Search box: enchantments
    enchantSearchBox =
        new EditBox(
            this.font,
            col2X + 8,
            bodyTop + 22,
            col2W - 16,
            18,
            Component.translatable("gui.enchantment-order-tool.search_enchants"));
    enchantSearchBox.setHint(Component.translatable("gui.enchantment-order-tool.search_enchants"));
    enchantSearchBox.setValue(enchantSearchQuery);
    enchantSearchBox.setResponder(q -> {
      enchantSearchQuery = q;
      enchantScroll = 0;
    });
    this.addRenderableWidget(enchantSearchBox);
  }

  // ========================================================================
  // Native UI sounds (Minecraft 26.4 1-arg SimpleSoundInstance.forUI)
  // ========================================================================
  private void playClick() {
    Minecraft.getInstance()
        .getSoundManager()
        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
  }

  private void playPlanReady() {
    Minecraft.getInstance()
        .getSoundManager()
        .play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.ANVIL_USE)));
  }

  // ========================================================================
  // Data helpers
  // ========================================================================
  private ItemStack getBookIcon() {
    if (bookIconCache == null) {
      bookIconCache = new ItemStack(Items.ENCHANTED_BOOK);
    }
    return bookIconCache;
  }

  private ItemStack getItemIcon(ItemDef def) {
    return iconCache.computeIfAbsent(
        def.id(),
        k -> {
          try {
            Identifier id = Identifier.parse(def.minecraftItemId());
            Item item = BuiltInRegistries.ITEM.getValue(id);
            return new ItemStack(item == Items.AIR ? Items.ENCHANTED_BOOK : item);
          } catch (Exception ignored) {
            return new ItemStack(Items.ENCHANTED_BOOK);
          }
        });
  }

  private ItemStack getSelectedItemIcon() {
    return EnchantmentData.getItem(state.selectedItemId)
        .map(this::getItemIcon)
        .orElseGet(this::getBookIcon);
  }

  private List<ItemDef> filteredItems() {
    String q =
        state.itemSearchQuery == null ? "" : state.itemSearchQuery.trim().toLowerCase(Locale.ROOT);
    if (q.isEmpty()) return EnchantmentData.ITEMS;
    List<ItemDef> out = new ArrayList<>();
    for (ItemDef item : EnchantmentData.ITEMS) {
      if (item.localizedName().toLowerCase(Locale.ROOT).contains(q) || item.id().contains(q)) {
        out.add(item);
      }
    }
    return out;
  }

  private List<EnchantDef> filteredEnchants() {
    List<EnchantDef> compatible =
        EnchantmentData.getCompatibleEnchants(state.selectedItemId, state.allowIncompatible);
    String q = enchantSearchQuery == null ? "" : enchantSearchQuery.trim().toLowerCase(Locale.ROOT);
    if (q.isEmpty()) return compatible;
    List<EnchantDef> out = new ArrayList<>();
    for (EnchantDef def : compatible) {
      if (def.localizedName().toLowerCase(Locale.ROOT).contains(q) || def.id().contains(q)) {
        out.add(def);
      }
    }
    return out;
  }

  private boolean isBlockedByConflict(EnchantDef def) {
    if (state.allowIncompatible || state.selectedEnchantLevels().containsKey(def.id())) {
      return false;
    }
    for (String chosen : state.selectedEnchantLevels().keySet()) {
      if (EnchantmentData.areIncompatible(chosen, def.id())) return true;
    }
    return false;
  }

  private void runAutoScan() {
    if (this.minecraft == null) return;

    InventoryScanner.ScanSnapshot snapshot = InventoryScanner.scan(this.minecraft);
    int loaded = state.applyScan(snapshot);
    enchantScroll = 0;
    stepsScroll = 0;
    playClick();

    if (loaded >= 1 && (loaded >= 2 || !"book".equals(state.selectedItemId))) {
      runOptimize();
    }
  }

  private void runOptimize() {
    if (state.isCalculating) return;

    int selectedCount = state.selectedEnchantLevels().size();
    if (selectedCount > 10 && !state.allowMany) {
      state.setResult(OptimizationResult.failure("gui.enchantment-order-tool.limit_warning"));
      return;
    }
    if (selectedCount > EnchantmentOptimizer.MAXIMUM_EXACT_ENCHANTMENTS) {
      state.setResult(
          OptimizationResult.failure(
              "gui.enchantment-order-tool.maximum_limit",
              EnchantmentOptimizer.MAXIMUM_EXACT_ENCHANTMENTS));
      return;
    }

    String itemId = state.selectedItemId;
    List<EnchantmentEntry> entries = state.toEntries();
    OptimizeMode mode = state.mode;
    PlannerState.CalculationToken token = state.beginCalculation();

    int initialWork = state.baseItemWork;
    List<EnchantmentEntry> baseEnchants = state.baseItemEnchants;
    Map<String, Integer> bookInitialWorks = state.bookInitialWorks;

    EnchantmentOptimizer.optimizeAsync(
            itemId, entries, mode, initialWork, baseEnchants, bookInitialWorks)
        .exceptionally(
            error -> OptimizationResult.failure("gui.enchantment-order-tool.calculation_error"))
        .thenAccept(result ->
            Minecraft.getInstance()
                .execute(() -> {
                  if (state.completeCalculation(token, result) && result.success()) {
                    playPlanReady();
                  }
                }));
  }

  // ========================================================================
  // Rendering (Minecraft 26.4 GuiGraphicsExtractor API)
  // ========================================================================
  @Override
  public void extractBackground(GuiGraphicsExtractor g) {
    // Suppress default vanilla dirt/blur background; custom backdrop is drawn in extractRenderState
  }

  @Override
  public void extractRenderState(GuiGraphicsExtractor g) {
    int mx = g.mouseX();
    int my = g.mouseY();

    // 1. Dark backdrop
    g.fill(0, 0, this.width, this.height, Theme.BACKDROP);

    // 2. Main shell with top amethyst accent bar
    Theme.drawElevatedCard(g, shellX, shellY, shellW, shellH, Theme.SHELL_BG, Theme.SHELL_BORDER);
    g.fill(shellX + 1, shellY + 1, shellX + shellW - 1, shellY + 3, Theme.AMETHYST);

    // Header with selected item icon, title, and subtitle
    g.item(getSelectedItemIcon(), shellX + 12, shellY + 12);
    g.text(this.font, this.title, shellX + 34, shellY + 11, Theme.TEXT_PRIMARY);
    String selName =
        EnchantmentData.getItem(state.selectedItemId)
            .map(ItemDef::localizedName)
            .orElse(state.selectedItemId);
    g.text(
        this.font,
        Component.translatable(
            "gui.enchantment-order-tool.subtitle", selName, state.selectedEnchantLevels().size()),
        shellX + 34,
        shellY + 23,
        Theme.TEXT_MUTED);

    // Close button
    boolean hoverClose = Theme.isInside(mx, my, closeX, closeY, closeW, closeH);
    Theme.drawPill(
        g,
        closeX,
        closeY,
        closeW,
        closeH,
        hoverClose ? Theme.DANGER_BG : Theme.BTN_BG,
        hoverClose ? Theme.DANGER : Theme.BTN_BORDER);
    g.text(
        this.font, "✕", closeX + 7, closeY + 6, hoverClose ? Theme.DANGER : Theme.TEXT_SECONDARY);

    // Scan button
    boolean hoverScan = Theme.isInside(mx, my, scanX, scanY, scanW, scanH);
    Theme.drawPill(
        g,
        scanX,
        scanY,
        scanW,
        scanH,
        hoverScan ? Theme.CARD_HOVER : Theme.BTN_BG,
        hoverScan ? Theme.CYAN : Theme.BTN_BORDER);
    Component scanTxt = Component.translatable("gui.enchantment-order-tool.scan");
    g.text(
        this.font,
        scanTxt,
        scanX + (scanW - this.font.width(scanTxt)) / 2,
        scanY + 6,
        hoverScan ? Theme.CYAN : Theme.TEXT_PRIMARY);

    // 3. Column containers
    Theme.drawElevatedCard(
        g, col1X, bodyTop, col1W, bodyBottom - bodyTop, Theme.PANEL_BG, Theme.PANEL_BORDER);
    Theme.drawElevatedCard(
        g, col2X, bodyTop, col2W, bodyBottom - bodyTop, Theme.PANEL_BG, Theme.PANEL_BORDER);
    Theme.drawElevatedCard(
        g, col3X, bodyTop, col3W, bodyBottom - bodyTop, Theme.PANEL_BG, Theme.PANEL_BORDER);

    // Column headers
    g.text(
        this.font,
        Component.translatable("gui.enchantment-order-tool.section.items"),
        col1X + 8,
        bodyTop + 8,
        Theme.CYAN);
    g.text(
        this.font,
        Component.translatable("gui.enchantment-order-tool.section.enchants"),
        col2X + 8,
        bodyTop + 8,
        Theme.AMETHYST);
    g.text(
        this.font,
        Component.translatable("gui.enchantment-order-tool.section.plan"),
        col3X + 8,
        bodyTop + 8,
        Theme.EMERALD);

    // 4. Column contents
    hoveredStep = null;
    renderItemList(g, mx, my);
    renderEnchantListAndTray(g, mx, my);
    renderRightPanel(g, mx, my);

    // 5. Render native EditBox search widgets on top
    super.extractRenderState(g);

    // 6. Draw delayed tooltips above all other UI elements.
    if (hoveredStep != null) {
      drawStepTooltip(g, hoveredStep, mx, my);
    }
    if (hoveredControlTooltip != null
        && System.currentTimeMillis() - controlHoverStartedAt >= 2_000L) {
      drawControlTooltip(g, hoveredControlTooltip, controlTooltipMouseX, controlTooltipMouseY);
    }
  }

  private void renderItemList(GuiGraphicsExtractor g, int mx, int my) {
    List<ItemDef> items = filteredItems();
    int listTop = bodyTop + 46;
    int rowH = 24;
    int gap = 3;
    int maxVisible = Math.max(1, (bodyBottom - listTop - 6) / (rowH + gap));
    int maxScroll = Math.max(0, items.size() - maxVisible);
    itemScroll = Math.max(0, Math.min(itemScroll, maxScroll));

    if (items.isEmpty()) {
      g.text(
          this.font,
          Component.translatable("gui.enchantment-order-tool.empty_items"),
          col1X + 10,
          listTop + 8,
          Theme.TEXT_MUTED);
      return;
    }

    for (int i = 0; i < maxVisible; i++) {
      int idx = i + itemScroll;
      if (idx >= items.size()) break;
      ItemDef def = items.get(idx);
      int x = col1X + 6;
      int y = listTop + i * (rowH + gap);
      int w = col1W - 12;

      boolean selected = def.id().equals(state.selectedItemId);
      boolean hovered = Theme.isInside(mx, my, x, y, w, rowH);

      int bg = selected ? Theme.CARD_ACTIVE : (hovered ? Theme.CARD_HOVER : Theme.CARD_BG);
      int bdr = selected ? Theme.CARD_ACTIVE_BDR : (hovered ? Theme.CYAN : Theme.PANEL_BORDER);
      Theme.drawCard(g, x, y, w, rowH, bg, bdr);

      // Left selection accent bar
      if (selected) {
        g.fill(x, y + 3, x + 2, y + rowH - 3, Theme.AMETHYST);
      }

      // Item icon slot
      g.fill(x + 4, y + 3, x + 22, y + 21, Theme.SLOT_BG);
      g.item(getItemIcon(def), x + 5, y + 4);

      String label = this.font.plainSubstrByWidth(def.localizedName(), w - 34);
      g.text(this.font, label, x + 26, y + 8, selected ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY);
    }
    drawScrollbar(
        g,
        col1X + col1W - 5,
        listTop,
        bodyBottom - listTop - 6,
        items.size(),
        maxVisible,
        itemScroll);
  }

  private void renderEnchantListAndTray(GuiGraphicsExtractor g, int mx, int my) {
    int trayH = 78;
    int trayTop = bodyBottom - trayH - 4;
    int listTop = bodyTop + 46;
    int rowH = 24;
    int gap = 3;
    int maxVisible = Math.max(1, (trayTop - listTop - 6) / (rowH + gap));

    List<EnchantDef> list = filteredEnchants();
    int maxScroll = Math.max(0, list.size() - maxVisible);
    enchantScroll = Math.max(0, Math.min(enchantScroll, maxScroll));

    if (list.isEmpty()) {
      g.text(
          this.font,
          Component.translatable("gui.enchantment-order-tool.empty_enchants"),
          col2X + 10,
          listTop + 8,
          Theme.TEXT_MUTED);
    } else {
      for (int i = 0; i < maxVisible; i++) {
        int idx = i + enchantScroll;
        if (idx >= list.size()) break;
        EnchantDef def = list.get(idx);
        int x = col2X + 6;
        int y = listTop + i * (rowH + gap);
        int w = col2W - 12;

        Integer activeLvl = state.selectedEnchantLevels().get(def.id());
        boolean blocked = isBlockedByConflict(def);
        boolean hovered = Theme.isInside(mx, my, x, y, w, rowH);

        int bg =
            activeLvl != null
                ? Theme.CARD_ACTIVE
                : (hovered && !blocked ? Theme.CARD_HOVER : Theme.CARD_BG);
        int bdr =
            activeLvl != null
                ? Theme.AMETHYST
                : (hovered && !blocked ? Theme.BTN_BORDER : Theme.PANEL_BORDER);
        Theme.drawCard(g, x, y, w, rowH, bg, bdr);

        // Enchanted book icon
        g.item(getBookIcon(), x + 4, y + 4);

        int textCol =
            blocked
                ? Theme.TEXT_MUTED
                : (activeLvl != null ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY);
        int pillsSpace = def.levelMax() * 17 + 8;
        String name = this.font.plainSubstrByWidth(def.localizedName(), w - 28 - pillsSpace);
        g.text(this.font, name, x + 23, y + 8, textCol);

        // Level pills (I .. V)
        int pillW = 15;
        int pillH = 16;
        int rightEdge = x + w - 4;
        for (int lvl = def.levelMax(); lvl >= 1; lvl--) {
          int px = rightEdge - pillW;
          int py = y + 4;
          boolean chosen = activeLvl != null && activeLvl == lvl;
          boolean pillHover = !blocked && Theme.isInside(mx, my, px, py, pillW, pillH);

          int pbg = chosen ? Theme.AMETHYST : (pillHover ? Theme.BTN_HOVER : Theme.SLOT_BG);
          int pbdr =
              chosen ? Theme.TEXT_PRIMARY : (pillHover ? Theme.AMETHYST : Theme.PANEL_BORDER);
          Theme.drawPill(g, px, py, pillW, pillH, pbg, pbdr);
          String roman = EnchantmentData.toRoman(lvl);
          int rw = this.font.width(roman);
          g.text(
              this.font,
              roman,
              px + (pillW - rw) / 2,
              py + 4,
              chosen ? Theme.TEXT_PRIMARY : (blocked ? Theme.TEXT_MUTED : Theme.TEXT_SECONDARY));
          rightEdge -= (pillW + 2);
        }
      }
      drawScrollbar(
          g,
          col2X + col2W - 5,
          listTop,
          trayTop - listTop - 6,
          list.size(),
          maxVisible,
          enchantScroll);
    }

    // Selected enchantments tray. Chips wrap into rows; the tray scrolls vertically
    // when the selection contains more entries than can fit on screen.
    trayTop = bodyBottom - trayH - 4;
    Theme.drawCard(g, col2X + 6, trayTop, col2W - 12, trayH, Theme.SLOT_BG, Theme.PANEL_BORDER);
    g.text(
        this.font,
        Component.translatable(
            "gui.enchantment-order-tool.section.selected", state.selectedEnchantLevels().size()),
        col2X + 12,
        trayTop + 4,
        Theme.TEXT_MUTED);

    if (state.selectedEnchantLevels().isEmpty()) {
      g.text(
          this.font,
          Component.translatable("gui.enchantment-order-tool.empty_selected"),
          col2X + 12,
          trayTop + 24,
          Theme.TEXT_MUTED);
    } else {
      List<SelectedChip> chips = buildSelectedChipLayout(trayTop);
      int visibleRows = 3;
      int totalRows = chips.stream().mapToInt(SelectedChip::row).max().orElse(-1) + 1;
      selectedScrollRows =
          Math.max(0, Math.min(selectedScrollRows, Math.max(0, totalRows - visibleRows)));
      for (SelectedChip chip : chips) {
        if (chip.row() < selectedScrollRows || chip.row() >= selectedScrollRows + visibleRows)
          continue;
        int y = chip.y() - selectedScrollRows * 17;
        boolean hoverChip = Theme.isInside(mx, my, chip.x(), y, chip.width(), 14);
        Theme.drawPill(
            g,
            chip.x(),
            y,
            chip.width(),
            14,
            hoverChip ? Theme.DANGER_BG : Theme.CARD_ACTIVE,
            hoverChip ? Theme.DANGER : Theme.AMETHYST);
        g.text(this.font, chip.text(), chip.x() + 4, y + 3, Theme.TEXT_PRIMARY);
      }
      if (totalRows > visibleRows) {
        drawScrollbar(
            g,
            col2X + col2W - 5,
            trayTop + 19,
            trayH - 23,
            totalRows,
            visibleRows,
            selectedScrollRows);
      }
    }
  }

  private List<SelectedChip> buildSelectedChipLayout(int trayTop) {
    List<SelectedChip> chips = new ArrayList<>();
    int left = col2X + 10;
    int right = col2X + col2W - 14;
    int x = left;
    int row = 0;
    int y = trayTop + 19;
    int maxWidth = Math.max(40, right - left);
    for (var entry : state.selectedEnchantLevels().entrySet()) {
      EnchantDef def = EnchantmentData.getEnchant(entry.getKey()).orElse(null);
      if (def == null) continue;
      String fullText =
          def.localizedName() + " " + EnchantmentData.toRoman(entry.getValue()) + " ×";
      int chipWidth = Math.min(this.font.width(fullText) + 10, maxWidth);
      if (x + chipWidth > right && x > left) {
        row++;
        x = left;
        y += 17;
      }
      String shown = this.font.plainSubstrByWidth(fullText, chipWidth - 8);
      chips.add(new SelectedChip(entry.getKey(), shown, x, y, chipWidth, row));
      x += chipWidth + 3;
    }
    return chips;
  }

  private void renderRightPanel(GuiGraphicsExtractor g, int mx, int my) {
    // 1. Segmented mode switch
    int halfW = modeSegW / 2;
    Theme.drawPill(g, modeSegX, modeSegY, modeSegW, modeSegH, Theme.SLOT_BG, Theme.PANEL_BORDER);
    boolean xpMode = state.mode == OptimizeMode.LEAST_XP;
    if (xpMode) {
      Theme.drawPill(
          g,
          modeSegX + 2,
          modeSegY + 2,
          halfW - 2,
          modeSegH - 4,
          Theme.AMETHYST_DARK,
          Theme.AMETHYST);
    } else {
      Theme.drawPill(
          g,
          modeSegX + halfW,
          modeSegY + 2,
          halfW - 2,
          modeSegH - 4,
          Theme.AMETHYST_DARK,
          Theme.AMETHYST);
    }
    Component xpLbl = Component.translatable("gui.enchantment-order-tool.mode.levels");
    Component pwLbl = Component.translatable("gui.enchantment-order-tool.mode.prior_work");
    g.text(
        this.font,
        xpLbl,
        modeSegX + (halfW - this.font.width(xpLbl)) / 2,
        modeSegY + 7,
        xpMode ? Theme.TEXT_PRIMARY : Theme.TEXT_MUTED);
    g.text(
        this.font,
        pwLbl,
        modeSegX + halfW + (halfW - this.font.width(pwLbl)) / 2,
        modeSegY + 7,
        !xpMode ? Theme.TEXT_PRIMARY : Theme.TEXT_MUTED);

    // 2. Toggle pills & Clear button
    drawTogglePill(
        g,
        incompatX,
        incompatY,
        incompatW,
        toggleH,
        Component.translatable("gui.enchantment-order-tool.toggle.incompatible").getString(),
        state.allowIncompatible,
        mx,
        my);
    drawTogglePill(
        g,
        manyX,
        manyY,
        manyW,
        toggleH,
        Component.translatable("gui.enchantment-order-tool.toggle.allow_many").getString(),
        state.allowMany,
        mx,
        my);

    boolean clearHover = Theme.isInside(mx, my, clearX, clearY, clearW, toggleH);
    Theme.drawPill(
        g,
        clearX,
        clearY,
        clearW,
        toggleH,
        clearHover ? Theme.DANGER_BG : Theme.BTN_BG,
        clearHover ? Theme.DANGER : Theme.BTN_BORDER);
    Component clrTxt = Component.translatable("gui.enchantment-order-tool.clear");
    g.text(
        this.font,
        clrTxt,
        clearX + (clearW - this.font.width(clrTxt)) / 2,
        clearY + 5,
        clearHover ? Theme.DANGER : Theme.TEXT_SECONDARY);

    String controlTooltip = null;
    if (Theme.isInside(mx, my, scanX, scanY, scanW, scanH)) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.scan";
    } else if (Theme.isInside(mx, my, incompatX, incompatY, incompatW, toggleH)) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.incompatible";
    } else if (Theme.isInside(mx, my, manyX, manyY, manyW, toggleH)) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.allow_many";
    } else if (clearHover) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.clear";
    } else if (Theme.isInside(mx, my, modeSegX, modeSegY, halfW, modeSegH)) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.least_xp";
    } else if (Theme.isInside(mx, my, modeSegX + halfW, modeSegY, modeSegW - halfW, modeSegH)) {
      controlTooltip = "gui.enchantment-order-tool.tooltip.min_penalty";
    }
    updateControlTooltip(controlTooltip, mx, my);

    // 3. Primary Calculate button
    boolean calcHover = !state.isCalculating && Theme.isInside(mx, my, calcX, calcY, calcW, calcH);
    int calcBg =
        state.isCalculating
            ? Theme.BTN_BG
            : (calcHover ? Theme.AMETHYST_HOVER : Theme.AMETHYST_DARK);
    int calcBdr = state.isCalculating ? Theme.PANEL_BORDER : Theme.AMETHYST;
    Theme.drawPill(g, calcX, calcY, calcW, calcH, calcBg, calcBdr);
    Component calcTxt =
        Component.translatable(
            state.isCalculating
                ? "gui.enchantment-order-tool.calculating"
                : "gui.enchantment-order-tool.calculate");
    g.text(
        this.font,
        calcTxt,
        calcX + (calcW - this.font.width(calcTxt)) / 2,
        calcY + 8,
        Theme.TEXT_PRIMARY);

    // 4. Results area
    int resTop = calcY + calcH + 10;
    OptimizationResult res = state.lastResult;

    if (res == null) {
      Theme.drawCard(g, col3X + 8, resTop, col3W - 16, 48, Theme.SLOT_BG, Theme.PANEL_BORDER);
      g.text(
          this.font,
          Component.translatable("gui.enchantment-order-tool.empty_plan.line1"),
          col3X + 16,
          resTop + 12,
          Theme.TEXT_MUTED);
      g.text(
          this.font,
          Component.translatable("gui.enchantment-order-tool.empty_plan.line2"),
          col3X + 16,
          resTop + 26,
          Theme.TEXT_MUTED);
      return;
    }

    if (!res.success()) {
      int textWidth = Math.max(40, col3W - 28);
      Component errorMessage =
          res.errorMessage() == null
              ? Component.translatable("gui.enchantment-order-tool.error.unknown")
              : res.errorMessage();
      List<net.minecraft.util.FormattedCharSequence> errorLines =
          this.font.split(errorMessage, textWidth);
      int lineHeight = 11;
      int availableHeight = Math.max(38, bodyBottom - resTop - 6);
      int cardHeight = Math.min(availableHeight, errorLines.size() * lineHeight + 14);
      Theme.drawCard(g, col3X + 8, resTop, col3W - 16, cardHeight, Theme.DANGER_BG, Theme.DANGER);
      int y = resTop + 7;
      for (var line : errorLines) {
        if (y + lineHeight > resTop + cardHeight - 4) break;
        g.text(this.font, line, col3X + 14, y, Theme.DANGER);
        y += lineHeight;
      }
      return;
    }

    // 3 Hero KPI cards
    int kpiGap = 4;
    int kpiW = (col3W - 16 - kpiGap * 2) / 3;
    int kpiH = 38;
    drawKpiCard(
        g,
        col3X + 8,
        resTop,
        kpiW,
        kpiH,
        Component.translatable("gui.enchantment-order-tool.stat.levels").getString(),
        String.valueOf(res.totalLevels()),
        Theme.EMERALD);
    drawKpiCard(
        g,
        col3X + 8 + kpiW + kpiGap,
        resTop,
        kpiW,
        kpiH,
        Component.translatable("gui.enchantment-order-tool.stat.xp_seq").getString(),
        String.valueOf(res.totalXpSequential()),
        Theme.CYAN);
    drawKpiCard(
        g,
        col3X + 8 + (kpiW + kpiGap) * 2,
        resTop,
        kpiW,
        kpiH,
        Component.translatable("gui.enchantment-order-tool.stat.penalty").getString(),
        String.valueOf(res.finalWorkPenalty()),
        Theme.AMBER);

    int remainingLevels = 0;
    for (MergeStep step : res.steps()) {
      if (!state.completedSteps.contains(step.stepNumber())) {
        remainingLevels += step.levelCost();
      }
    }

    int statusY = resTop + kpiH + 5;
    int playerLvls =
        (this.minecraft != null && this.minecraft.player != null)
            ? this.minecraft.player.experienceLevel
            : state.playerExperienceLevel;
    Component xpStatus =
        Component.translatable(
            "gui.enchantment-order-tool.scan.xp_status", playerLvls, remainingLevels);
    int xpPillW = this.font.width(xpStatus) + 12;
    Theme.drawPill(g, col3X + 8, statusY - 2, xpPillW, 13, Theme.DONE_BG, Theme.EMERALD);
    g.text(this.font, xpStatus, col3X + 14, statusY + 1, Theme.EMERALD);

    // Interactive step-by-step merge cards with icons
    int stepsTop = statusY + 15;
    int cardH = 40;
    int gap = 4;
    int maxVisible = Math.max(1, (bodyBottom - stepsTop - 6) / (cardH + gap));
    int maxScroll = Math.max(0, res.steps().size() - maxVisible);
    stepsScroll = Math.max(0, Math.min(stepsScroll, maxScroll));

    for (int i = 0; i < maxVisible; i++) {
      int idx = i + stepsScroll;
      if (idx >= res.steps().size()) break;
      MergeStep step = res.steps().get(idx);
      int x = col3X + 8;
      int y = stepsTop + i * (cardH + gap);
      int w = col3W - 16;

      boolean done = state.completedSteps.contains(step.stepNumber());
      boolean hover = Theme.isInside(mx, my, x, y, w, cardH);
      if (hover) {
        hoveredStep = step;
      }
      int bg = done ? Theme.DONE_BG : (hover ? Theme.CARD_HOVER : Theme.CARD_BG);
      int bdr = done ? Theme.DONE_BDR : (hover ? Theme.CYAN : Theme.PANEL_BORDER);
      Theme.drawElevatedCard(g, x, y, w, cardH, bg, bdr);

      // Step number badge
      Theme.drawPill(g, x + 5, y + 6, 16, 16, done ? Theme.DONE_BDR : Theme.AMETHYST_DARK, 0);
      String numStr = done ? "✓" : String.valueOf(step.stepNumber());
      g.text(
          this.font,
          numStr,
          x + 5 + (16 - this.font.width(numStr)) / 2,
          y + 10,
          Theme.TEXT_PRIMARY);

      // Visual merge icons: [Left] + [Right] -> [Result]
      ItemStack leftIcon = step.leftIsBook() ? getBookIcon() : getSelectedItemIcon();
      ItemStack rightIcon = step.rightIsBook() ? getBookIcon() : getSelectedItemIcon();
      g.item(leftIcon, x + 25, y + 3);
      g.text(this.font, "+", x + 44, y + 7, Theme.TEXT_MUTED);
      g.item(rightIcon, x + 52, y + 3);
      g.text(this.font, "→", x + 71, y + 7, Theme.CYAN);
      g.item(leftIcon, x + 81, y + 3);

      // Level cost pill (right-aligned)
      String costTxt =
          Component.translatable("gui.enchantment-order-tool.step.cost", step.levelCost())
              .getString();
      int cw = this.font.width(costTxt) + 10;
      int costCol = step.levelCost() >= 30 ? Theme.AMBER : Theme.EMERALD;
      Theme.drawPill(g, x + w - cw - 6, y + 5, cw, 14, Theme.SLOT_BG, costCol);
      g.text(this.font, costTxt, x + w - cw - 1, y + 8, costCol);

      // Step description text
      String desc = step.leftLabel() + " + " + step.rightLabel();
      g.text(
          this.font,
          this.font.plainSubstrByWidth(desc, w - 12),
          x + 6,
          y + 25,
          done ? Theme.EMERALD : Theme.TEXT_SECONDARY);
    }
    drawScrollbar(
        g,
        col3X + col3W - 5,
        stepsTop,
        bodyBottom - stepsTop - 6,
        res.steps().size(),
        maxVisible,
        stepsScroll);
  }

  private void drawTogglePill(
      GuiGraphicsExtractor g,
      int x,
      int y,
      int w,
      int h,
      String label,
      boolean active,
      int mx,
      int my) {
    boolean hover = Theme.isInside(mx, my, x, y, w, h);
    int bg = active ? Theme.CARD_ACTIVE : (hover ? Theme.BTN_HOVER : Theme.BTN_BG);
    int bdr = active ? Theme.AMETHYST : (hover ? Theme.CYAN : Theme.BTN_BORDER);
    Theme.drawPill(g, x, y, w, h, bg, bdr);
    String txt = (active ? "● " : "○ ") + label;
    g.text(
        this.font,
        txt,
        x + (w - this.font.width(txt)) / 2,
        y + 5,
        active ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY);
  }

  private void drawKpiCard(
      GuiGraphicsExtractor g, int x, int y, int w, int h, String title, String value, int accent) {
    Theme.drawCard(g, x, y, w, h, Theme.SLOT_BG, Theme.PANEL_BORDER);
    g.fill(x + 1, y + 1, x + w - 1, y + 2, accent);
    g.text(this.font, title, x + (w - this.font.width(title)) / 2, y + 7, Theme.TEXT_MUTED);
    g.text(this.font, value, x + (w - this.font.width(value)) / 2, y + 20, accent);
  }

  private void drawScrollbar(
      GuiGraphicsExtractor g,
      int trackX,
      int trackY,
      int trackH,
      int totalItems,
      int visibleItems,
      int scrollOffset) {
    if (totalItems <= visibleItems) return;
    g.fill(trackX, trackY, trackX + 3, trackY + trackH, Theme.SLOT_BG);
    int thumbH = Math.max(18, (int) ((double) visibleItems / totalItems * trackH));
    int maxScroll = Math.max(1, totalItems - visibleItems);
    int thumbY = trackY + (int) ((double) scrollOffset / maxScroll * (trackH - thumbH));
    g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, Theme.AMETHYST);
  }

  private void updateControlTooltip(String key, int mouseX, int mouseY) {
    if (!Objects.equals(hoveredControlTooltip, key)) {
      hoveredControlTooltip = key;
      controlHoverStartedAt = System.currentTimeMillis();
    }
    controlTooltipMouseX = mouseX;
    controlTooltipMouseY = mouseY;
  }

  private void drawControlTooltip(GuiGraphicsExtractor g, String translationKey, int mx, int my) {
    int maxWidth = Math.min(230, Math.max(120, this.width - 24));
    List<net.minecraft.util.FormattedCharSequence> lines =
        this.font.split(Component.translatable(translationKey), maxWidth - 16);
    int boxWidth = 0;
    for (var line : lines) boxWidth = Math.max(boxWidth, this.font.width(line));
    boxWidth += 16;
    int boxHeight = lines.size() * 11 + 10;
    int x = mx + 12;
    int y = my + 14;
    if (x + boxWidth > this.width - 6) x = mx - boxWidth - 10;
    if (y + boxHeight > this.height - 6) y = this.height - boxHeight - 6;
    x = Math.max(6, x);
    y = Math.max(6, y);
    Theme.drawElevatedCard(g, x, y, boxWidth, boxHeight, 0xF50E111A, Theme.AMETHYST);
    int lineY = y + 6;
    for (var line : lines) {
      g.text(this.font, line, x + 8, lineY, Theme.TEXT_PRIMARY);
      lineY += 11;
    }
  }

  private void drawStepTooltip(GuiGraphicsExtractor g, MergeStep step, int mx, int my) {
    List<Component> lines =
        List.of(
            Component.translatable(
                "gui.enchantment-order-tool.tooltip.step.header",
                step.stepNumber(),
                step.levelCost(),
                step.xpCost()),
            Component.translatable(
                "gui.enchantment-order-tool.tooltip.step.target", step.leftLabel()),
            Component.translatable(
                "gui.enchantment-order-tool.tooltip.step.sacrifice", step.rightLabel()),
            Component.translatable(
                "gui.enchantment-order-tool.tooltip.step.next_penalty",
                step.resultingWorkPenalty()));

    int maxLineW = 240;
    List<net.minecraft.util.FormattedCharSequence> wrapped = new ArrayList<>();
    for (Component line : lines) {
      wrapped.addAll(this.font.split(line, maxLineW));
    }

    int boxW = 0;
    for (var seq : wrapped) {
      boxW = Math.max(boxW, this.font.width(seq));
    }
    boxW += 16;
    int lineH = 11;
    int boxH = wrapped.size() * lineH + 10;

    int tx = mx + 12;
    int ty = my + 12;
    if (tx + boxW > this.width - 6) tx = mx - boxW - 10;
    if (ty + boxH > this.height - 6) ty = this.height - boxH - 6;
    if (tx < 6) tx = 6;
    if (ty < 6) ty = 6;

    Theme.drawElevatedCard(g, tx, ty, boxW, boxH, 0xF50E111A, Theme.AMETHYST);
    int ly = ty + 6;
    for (int i = 0; i < wrapped.size(); i++) {
      int color = (i == 0) ? Theme.AMETHYST : Theme.TEXT_PRIMARY;
      g.text(this.font, wrapped.get(i), tx + 8, ly, color);
      ly += lineH;
    }
  }

  // Input handling
  @Override
  public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
    double mx = event.x();
    double my = event.y();

    // Let search boxes handle clicks ONLY when clicking directly inside them
    if (itemSearchBox != null
        && Theme.isInside(
            mx,
            my,
            itemSearchBox.getX(),
            itemSearchBox.getY(),
            itemSearchBox.getWidth(),
            itemSearchBox.getHeight())) {
      this.setFocused(itemSearchBox);
      return itemSearchBox.mouseClicked(event, doubleClick);
    }
    if (enchantSearchBox != null
        && Theme.isInside(
            mx,
            my,
            enchantSearchBox.getX(),
            enchantSearchBox.getY(),
            enchantSearchBox.getWidth(),
            enchantSearchBox.getHeight())) {
      this.setFocused(enchantSearchBox);
      return enchantSearchBox.mouseClicked(event, doubleClick);
    }

    // Clicked outside search boxes: clear text focus so custom buttons always respond
    this.setFocused(null);

    if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;

    // Close button
    if (Theme.isInside(mx, my, closeX, closeY, closeW, closeH)) {
      playClick();
      this.onClose();
      return true;
    }

    // Scan button
    if (Theme.isInside(mx, my, scanX, scanY, scanW, scanH)) {
      runAutoScan();
      return true;
    }

    // Segmented mode toggle
    if (Theme.isInside(mx, my, modeSegX, modeSegY, modeSegW, modeSegH)) {
      state.setMode(
          (mx < modeSegX + modeSegW / 2.0) ? OptimizeMode.LEAST_XP : OptimizeMode.LEAST_PRIOR_WORK);
      playClick();
      return true;
    }

    // Option toggles
    if (Theme.isInside(mx, my, incompatX, incompatY, incompatW, toggleH)) {
      state.allowIncompatible = !state.allowIncompatible;
      enchantScroll = 0;
      playClick();
      return true;
    }
    if (Theme.isInside(mx, my, manyX, manyY, manyW, toggleH)) {
      state.allowMany = !state.allowMany;
      playClick();
      return true;
    }
    if (Theme.isInside(mx, my, clearX, clearY, clearW, toggleH)) {
      state.clearSelection();
      stepsScroll = 0;
      playClick();
      return true;
    }

    // Calculate button
    if (!state.isCalculating && Theme.isInside(mx, my, calcX, calcY, calcW, calcH)) {
      playClick();
      runOptimize();
      return true;
    }

    // Item list selection
    List<ItemDef> items = filteredItems();
    int itemListTop = bodyTop + 46;
    int itemRowH = 24;
    int itemGap = 3;
    int maxItems = Math.max(1, (bodyBottom - itemListTop - 6) / (itemRowH + itemGap));
    for (int i = 0; i < maxItems; i++) {
      int idx = i + itemScroll;
      if (idx >= items.size()) break;
      int x = col1X + 6;
      int y = itemListTop + i * (itemRowH + itemGap);
      int w = col1W - 12;
      if (Theme.isInside(mx, my, x, y, w, itemRowH)) {
        state.selectItem(items.get(idx).id());
        enchantScroll = 0;
        stepsScroll = 0;
        playClick();
        return true;
      }
    }

    // Enchantment list & level pills
    int trayH = 78;
    int trayTop = bodyBottom - trayH - 4;
    int enchListTop = bodyTop + 46;
    int enchRowH = 24;
    int enchGap = 3;
    int maxEnch = Math.max(1, (trayTop - enchListTop - 6) / (enchRowH + enchGap));
    List<EnchantDef> list = filteredEnchants();
    for (int i = 0; i < maxEnch; i++) {
      int idx = i + enchantScroll;
      if (idx >= list.size()) break;
      EnchantDef def = list.get(idx);
      int x = col2X + 6;
      int y = enchListTop + i * (enchRowH + enchGap);
      int w = col2W - 12;
      if (Theme.isInside(mx, my, x, y, w, enchRowH)) {
        if (isBlockedByConflict(def)) {
          return true;
        }
        int pillW = 15;
        int pillH = 16;
        int rightEdge = x + w - 4;
        for (int lvl = def.levelMax(); lvl >= 1; lvl--) {
          int px = rightEdge - pillW;
          int py = y + 4;
          if (Theme.isInside(mx, my, px, py, pillW, pillH)) {
            Integer cur = state.selectedEnchantLevels().get(def.id());
            if (cur != null && cur == lvl) {
              state.removeEnchantment(def.id());
            } else {
              state.setEnchantLevel(def.id(), lvl);
            }
            playClick();
            return true;
          }
          rightEdge -= (pillW + 2);
        }
        // Click outside pills toggles max level
        if (state.selectedEnchantLevels().containsKey(def.id())) {
          state.removeEnchantment(def.id());
        } else {
          state.setEnchantLevel(def.id(), def.levelMax());
        }
        playClick();
        return true;
      }
    }

    // Selected enchantments tray chips
    if (!state.selectedEnchantLevels().isEmpty()
        && Theme.isInside(mx, my, col2X + 6, trayTop, col2W - 12, trayH)) {
      List<SelectedChip> chips = buildSelectedChipLayout(trayTop);
      int visibleRows = 3;
      int totalRows = chips.stream().mapToInt(SelectedChip::row).max().orElse(-1) + 1;
      selectedScrollRows =
          Math.max(0, Math.min(selectedScrollRows, Math.max(0, totalRows - visibleRows)));

      for (SelectedChip chip : chips) {
        if (chip.row() < selectedScrollRows || chip.row() >= selectedScrollRows + visibleRows) {
          continue;
        }
        int y = chip.y() - selectedScrollRows * 17;
        if (Theme.isInside(mx, my, chip.x(), y, chip.width(), 14)) {
          state.removeEnchantment(chip.id());
          // Clamp scroll immediately in case removing this chip shrinks the tray row count.
          List<SelectedChip> remaining = buildSelectedChipLayout(trayTop);
          int remainingRows = remaining.stream().mapToInt(SelectedChip::row).max().orElse(-1) + 1;
          selectedScrollRows =
              Math.max(0, Math.min(selectedScrollRows, Math.max(0, remainingRows - visibleRows)));
          playClick();
          return true;
        }
      }
      return true;
    }

    return false;
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
    int delta = scrollY > 0 ? -1 : 1;
    if (mouseX >= col1X && mouseX <= col1X + col1W) {
      itemScroll = Math.max(0, itemScroll + delta);
      return true;
    }
    if (mouseX >= col2X && mouseX <= col2X + col2W) {
      int trayTop = bodyBottom - 78 - 4;
      if (mouseY >= trayTop) {
        List<SelectedChip> chips = buildSelectedChipLayout(trayTop);
        int totalRows = chips.stream().mapToInt(SelectedChip::row).max().orElse(-1) + 1;
        selectedScrollRows =
            Math.max(0, Math.min(Math.max(0, totalRows - 3), selectedScrollRows + delta));
      } else {
        enchantScroll = Math.max(0, enchantScroll + delta);
      }
      return true;
    }
    if (mouseX >= col3X && mouseX <= col3X + col3W) {
      stepsScroll = Math.max(0, stepsScroll + delta);
      return true;
    }
    return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
  }

  @Override
  public void onClose() {
    Minecraft.getInstance().gui.setScreen(parent);
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }
}
