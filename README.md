# Enchantment Order Tool

A client-side Minecraft Fabric mod which allows you to calculate the **optimal** order to combine **enchanted books** and **gear** so you spend the **least XP** or keep the **lowest prior work penalty** without hitting `"Too Expensive!"`.

This mod is a Java port of [Minecraft Enchantment Ordering Tool](https://iamcal.github.io/enchant-order/) by **Cal Henderson** for a more **convenient** and **practical** experience without having to leave the game. For more information about how the tool works, check the source code: [enchant-order](https://github.com/iamcal/enchant-order).

<img width="1358" height="687" alt="2026-12-13_18 40 12" src="https://github.com/user-attachments/assets/7451c8df-44b6-41c5-8758-8e4bcc7c8d86" />

<img width="1358" height="687" alt="2026-12-14_22 04 06" src="https://github.com/user-attachments/assets/0e5dcb0b-c7ad-4613-aa24-ff2a71108ba3" />

<img width="1358" height="687" alt="2026-12-14_22 05 58" src="https://github.com/user-attachments/assets/4e45013e-01fa-4293-8044-8c0ff4bd99ac" />


---

## Features

- **Two optimization modes**:
  - **Least XP** — minimizes total experience spent across all anvil steps.
  - **Min Penalty** — minimizes the final prior work penalty.
- **Exact-search limits**: up to 10 enchantments by default, or 14 when the **11–14** option is enabled (The exact search is exponential, so larger selections are rejected rather than risking an unresponsive client.)
- **All 25 items & 43 enchantments** supported by category (**Armor**, **Weapons**, **Tools**, **Utility / Book**).
- **Practical and easy GUI**:
  - Live search bars for both items and enchantments.
  - Minecraft item and enchanted book icons throughout the lists and merge steps.
  - Interactive numeral level pills (`I`–`V`) and conflict dimming.
  - Selected enchantments tray with clickable chips to remove entries quickly.
  - Visual scrollbars and native UI/anvil/XP sound feedback.
  - Tooltips to help users understand the purpose of each function.
  - **Step-by-step cards**: click any step to check it off as you finish it on the anvil. Once all steps are checked off, the checklist automatically resets, ready for your next use.
- **Persistent state**: your selected item, enchantments, calculated plan, and completed steps stay saved when you close and reopen the screen.
- **Anvil integration**: adds a compact **Order** button right next to the vanilla Anvil GUI.
- Works in singleplayer and multiplayer servers without server-side installation.
- Support for translations

---

## Requirements

| Dependency | Version |
| :--- | :--- |
| **Minecraft** | `26.4` |
| **Java** | `25 or newer` |
| **Fabric Loader** | `0.20.1 or newer` |
| **Fabric API** | `0.169.4+26.4 or newer` |

---

## Usage

1. Press **`O`** in-game (customizable in *Options → Controls → Key Binds*), or open an **Anvil** and click the **Order** button.
2. Search or scroll to pick the **item to enchant** on the left.
3. Choose your desired **enchantments and levels** in the center list (incompatible choices dim automatically unless you toggle **Incompat.**).
4. Choose **Least XP** or **Min Penalty** on the right, and click **Calculate Optimal Order**.
5. Follow the steps and click each card to mark it complete.

---

## Building from Source

This project targets **Minecraft 26.4** with **Fabric Loom 1.19** and **Gradle 9.8.2**.

```bash
git clone https://github.com/scarsdy/Enchantment-Order-Tool
cd Enchantment-Order-Tool
./gradlew build
```
The compiled mod jar will be generated in build/libs/.

---

## Credits

- Original web tool and optimization algorithm by [Cal Henderson](https://github.com/iamcal)
