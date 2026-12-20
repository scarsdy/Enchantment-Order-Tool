# Enchantment Order Tool

A client-side Minecraft Fabric mod which allows you to calculate the **optimal** order to combine **enchanted books** and **gear** so you spend the **least XP** or keep the **lowest prior work penalty** without hitting `"Too Expensive!"`.

This mod is a Java port of [Minecraft Enchantment Ordering Tool](https://iamcal.github.io/enchant-order/) by **Cal Henderson** for a more **convenient** and **practical** experience without having to leave the game. For more information about how the tool works, check the source code: [enchant-order](https://github.com/iamcal/enchant-order).

<img width="1358" height="687" alt="2026-12-15_16 18 13" src="https://github.com/user-attachments/assets/6a90e661-8899-4269-aa2c-13b57b2f0a6a" />

---
<img width="1358" height="687" alt="2026-12-15_16 19 00" src="https://github.com/user-attachments/assets/45c0e84f-a556-447c-b787-c9fa31016bc0" />

---

<img width="1358" height="687" alt="2026-12-15_16 19 16" src="https://github.com/user-attachments/assets/469b30b1-5ca9-4b35-aec5-8eb8742d1c99" />

---

<img width="1358" height="687" alt="2026-12-15_16 19 38" src="https://github.com/user-attachments/assets/3bcaa775-61d5-4307-a1ab-f9d62f2fcd1d" />

---

<img width="1358" height="687" alt="2026-12-15_16 19 54" src="https://github.com/user-attachments/assets/663f08f8-942e-447e-935a-5b2a822adc7b" />




---


## Features

- **Two optimization modes**:
  - **Least XP** — minimizes total experience spent across all anvil steps.
  - **Min Penalty** — minimizes the final prior work penalty.
- **Exact-search limits**: up to 10 enchantments by default, or 14 when the **11–14** option is enabled (The exact search is exponential, so larger selections are rejected rather than risking an unresponsive client.)
- **All 25 items & 43 enchantments** supported by category (`Armor`, `Weapons`, `Tools`, `Utility` / `Book`).
- **Inventory Scanner & XP tracker**:
  - Click **Scan** to detect your enchantable gear (prioritizing items already in progress over finished or unstarted gear), compatible enchanted books from your inventory, and your current XP level.
  - Displays remaining required XP levels, updating automatically as you complete steps.
- **Initial Work Penalty Support:** Detects the initial anvil repair cost from both your target item and enchanted books. When you carry duplicate books with the same enchantment and level, it automatically picks the cheapest one. This means the optimizer will work with items or any books that already has prior work.
- **Matching enchantments**: Support combining a book with a matching enchantment on the item (e.g `Efficiency IV` + `Efficiency IV` → `Efficiency V`).
- **Practical and easy GUI**:
  - Live search bars for both items and enchantments.
  - Minecraft item and enchanted book icons throughout the lists and merge steps.
  - Interactive numeral level pills (`I`–`V`) and conflict dimming.
  - Selected enchantments tray with clickable chips to remove entries quickly.
  - Visual scrollbars and native UI/anvil/XP sound feedback.
  - Tooltips to help users understand the purpose of each function.
  - **Automatic steps tracking**: merge steps are checked off automatically with a green highlight and sound as you combine them on the anvil. Once all steps are finished, the planner resets automatically for your next use.
- **Anvil integration and overlay**:
  - Adds a compact **Order** button right next to the Anvil GUI.
  - Displays a **step card** alongside the anvil showing the next pending step, icons, and XP cost.
  - Highlights matching items and enchantments directly in your inventory and the target anvil slots.
  - Highlights wrong items in anvil slots and pause highlighting for the other slot until matching items are found again.
- **Persistent state**: your selected item, enchantments, calculated plan, and completed steps stay saved when you close and reopen the screen.
- Works in singleplayer and multiplayer servers without server-side installation.
- Support for translations

---

## Requirements

| Dependency | Version |
| :--- | :--- |
| **Minecraft** | `26.4 - 26.4.1` |
| **Java** | `25 or newer` |
| **Fabric Loader** | `0.20.1 or newer` |
| **Fabric API** | `0.169.4+26.4 or newer` |

---

## Usage

1. Press **`O`** in-game (customizable in *Options → Controls → Key Binds*), or open an **Anvil** and click the **Order** button.
2. Search or scroll to pick the **item to enchant** on the left.
3. Choose your desired **enchantments and levels** in the center list or click **Scan** to auto-load your gear/tools and books from your inventory.
4. Choose **Least XP** or **Min Penalty** on the right, and click **Calculate Optimal Order** (if not already calculated by Scan).
5. Close the GUI (x) and open the **Anvil** and follow the step card and highlighted inventory slots—each step until you finish to combine all your books.
---

## Building from Source

This project targets **Minecraft 26.4.1** with **Fabric Loom 1.20** and **Gradle 9.9.4**.

```bash
git clone https://github.com/scarsdy/Enchantment-Order-Tool
cd Enchantment-Order-Tool
./gradlew build
```
The compiled mod jar will be generated in build/libs/.

---

## Credits

- Original web tool and optimization algorithm by [Cal Henderson](https://github.com/iamcal)
