package by.scarsdy.enchamentordertool.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Distinct "Obsidian Forge" dark card palette for Enchantment Ordering Tool.
 */
public final class Theme {
	// Surfaces
	public static final int BACKDROP        = 0xD8080A10;
	public static final int SHELL_BG        = 0xF5111520;
	public static final int SHELL_BORDER    = 0xFF283147;
	public static final int SHELL_HIGHLIGHT = 0x33FFFFFF;

	public static final int PANEL_BG        = 0xFF161B2A;
	public static final int PANEL_BORDER    = 0xFF252E44;
	public static final int CARD_BG         = 0xFF1C2235;
	public static final int CARD_HOVER      = 0xFF252D45;
	public static final int CARD_ACTIVE     = 0xFF2C1E4A;
	public static final int CARD_ACTIVE_BDR = 0xFFA855F7;

	public static final int SLOT_BG         = 0xFF111623;
	public static final int DONE_BG         = 0xFF10261E;
	public static final int DONE_BDR        = 0xFF22C55E;
	public static final int DANGER_BG       = 0xFF2E1419;

	// Accents
	public static final int AMETHYST        = 0xFFA855F7;
	public static final int AMETHYST_DARK   = 0xFF6D28D9;
	public static final int AMETHYST_HOVER  = 0xFF7C3AED;
	public static final int CYAN            = 0xFF38BDF8;
	public static final int EMERALD         = 0xFF4ADE80;
	public static final int AMBER           = 0xFFFBBF24;
	public static final int DANGER          = 0xFFF87171;

	// Text
	public static final int TEXT_PRIMARY    = 0xFFF8FAFC;
	public static final int TEXT_SECONDARY  = 0xFFCBD5E1;
	public static final int TEXT_MUTED      = 0xFF64748B;

	// Buttons
	public static final int BTN_BG          = 0xFF20273B;
	public static final int BTN_HOVER       = 0xFF2B3550;
	public static final int BTN_BORDER      = 0xFF334155;

	public static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
		g.fill(x, y, x + w, y + h, bg);

		g.fill(x, y, x + w, y + 1, border);
		g.fill(x, y + h - 1, x + w, y + h, border);
		g.fill(x, y, x + 1, y + h, border);
		g.fill(x + w - 1, y, x + w, y + h, border);
	}

	public static void drawElevatedCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
		drawCard(g, x, y, w, h, bg, border);
		
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
	}

	public static void drawPill(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
		g.fill(x + 1, y, x + w - 1, y + h, bg);
		g.fill(x, y + 1, x + w, y + h - 1, bg);
		if (border != 0) {
			g.fill(x + 1, y, x + w - 1, y + 1, border);
			g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
			g.fill(x, y + 1, x + 1, y + h - 1, border);
			g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
		}
	}

	public static boolean isInside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
	
	private Theme() {}
}
