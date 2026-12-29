# Item-lock

Item-lock 是 Paper 1.21 以上（含 26.x）的物品保護插件。把任務道具、自訂裝備、代幣等物品登錄為「樣本」後，這些物品只能放在純儲存容器裡，無法被鐵砧、砂輪、熔爐、合成台或其他插件的介面加工、修改或吞掉。比對已針對效能最佳化：材質沒有樣本的物品只需一次查表，不讀取物品資料。


> **版本檢查提示**：若伺服器有安裝 [HttpHub](https://github.com/clre20/HttpHub)，本插件自動由 HttpHub 集中處理版本檢查與管理員登入通知，避免各插件自開連線與背景執行緒。

## 功能特性

- **樣本比對**：
  * 依材質建立索引，大部分物品不需要任何比對
  * 忽略耐久消耗與鐵砧修復成本，用過、修過的物品仍算同一個
  * 已繪製地圖比對 map_id；其餘名稱、Lore、附魔、自訂模型、PDC 等全部要相同
  * 樣本可開啟「比對時忽略附魔」（`ignore-enchantments`），加了附魔後仍算同一個
  * 比對時忽略 MythicMobs 的物品標記（`ignore-mythicmobs-type`），物品改成 MM 物品後舊樣本仍對得上
  * 比對時忽略「無法破壞」（`ignore-unbreakable`），物品之後加上無法破壞仍受保護
  * ItemSkin 套用的外觀與隱藏標籤不影響比對
- **只能放在純儲存容器**：
  * 箱子、陷阱箱、大箱子、木桶、潛影盒、末影箱、玩家背包
  * 其他介面擋下點擊放入、Shift 移入、數字鍵交換、拖曳、雙擊收集
  * 樣本可開啟「允許鐵砧」（`allow-anvil`）：可以放進鐵砧修理或附魔（例如經驗修補），但改名或被當成材料吃掉會被擋下；建議同時開啟 `ignore-enchantments`
  * 樣本可開啟「允許鍛造台」（`allow-smithing`）：可以放進鍛造台從鑽石升級成獄髓，升級後仍受同一個樣本保護；改名、加紋飾、被當成模板或材料會被擋下
- **箱子介面管理**：
  * `/itemlock gui` 列出所有樣本，左鍵進入設定
  * 每個樣本可個別設定 9 個開關（跟隨全域／強制開／強制關）
  * 全部左鍵操作，刪除需點兩下確認
  * 樣本檔放在 `templates/`，可以用子資料夾分類
- **世界互動防護**：
  * 副手：擋 F 換手、`/geyser offhand`、副手槽；殘留時自動移回背包
  * 禁止放置方塊、禁止右鍵機器方塊、禁止放進展示框或盔甲架；每個開關只管自己那件事，不會互相蓋過
  * 受保護物品不能放進收納袋
  * 合成格內有受保護物品時清空產物（防地圖複製）
  * 可選禁止丟出；掉落物免疫火焰、爆炸，生物不能撿
  * 受保護的掉落物快掉出世界時，會還給丟出的玩家（不在線就送到世界出生點）
- **漏斗**：
  * 可分別設定漏斗搬運與吸取掉落物；搬運只會送進漏斗與白名單容器，不會進投擲器、熔爐等
- **相容外掛**：
  * Shopkeepers（交易與編輯介面）、eShulkerBox（手持潛影盒）
  * AdvancedSpyInventory（/invsee、/enderchest）、Cmail（郵件附件）、ItemSkin（外觀編輯介面）、CustomInvAudit（/ca 介面可依白名單取出受保護物品）
- **低資源用量**：
  * 主執行緒只做必要判斷；寫檔在背景執行緒批次處理
  * 版本檢查快取 10 分鐘，不輪詢
- **設定與訊息**：
  * 所有文字都在 `messages.yml`，支援 MiniMessage 與 & 顏色碼
  * `config.yml`、`messages.yml` 啟動與重載時自動補齊缺少的項目

## 指令與權限

主指令為 `/itemlock`。

| 指令 | 說明 | 執行者 | 權限節點 | 預設 |
| :--- | :--- | :--- | :--- | :--- |
| `/itemlock help` | 列出有權限的指令 | 遊戲內／後台 | `itemlock.help` | OP |
| `/itemlock gui` | 開啟樣本列表介面 | 玩家 | `itemlock.list` | OP |
| `/itemlock list` | 玩家開介面，後台顯示文字列表 | 遊戲內／後台 | `itemlock.list` | OP |
| `/itemlock edit <名稱>` | 開啟樣本設定介面 | 玩家 | `itemlock.edit` | OP |
| `/itemlock add <名稱> [-f]` | 把主手物品設為樣本（`-f` 覆蓋） | 玩家 | `itemlock.add` | OP |
| `/itemlock remove <名稱>` | 刪除樣本 | 遊戲內／後台 | `itemlock.remove` | OP |
| `/itemlock check` | 檢查主手物品是否受保護 | 玩家 | `itemlock.check` | OP |
| `/itemlock whitelist <storage\|interact> [add\|remove] [方塊\|#標籤]` | 查看或修改方塊白名單；不加方塊時用準心指著的方塊，改完立即生效 | 遊戲內／後台 | `itemlock.whitelist` | OP |
| `/itemlock reload` | 重新載入設定、訊息與樣本 | 遊戲內／後台 | `itemlock.reload` | OP |
| `/itemlock version` | 檢查 GitHub 新版本 | 遊戲內／後台 | `itemlock.version` | OP |

> - `itemlock.admin` 包含以上全部權限
> - 有 `itemlock.version` 的玩家登入 3 秒後，若有新版本會收到提醒
> - 名稱只能用英數字、`_`、`-`，最多 32 字

## 使用範例

### 1. 保護一把自訂武器
1. 手持武器輸入：
```bash
/itemlock add dragon_sword
```
2. 之後這把武器（含磨損、修理過的）都不能放進鐵砧、砂輪等介面。

### 2. 讓某個樣本禁止丟出
1. 開啟設定：
```bash
/itemlock edit dragon_sword
```
2. 左鍵點「禁止丟出」，切換成「強制開」。
3. 設定會在 10 秒內自動存檔（關服時也會存）。

### 3. 關閉更新檢查
在 `config.yml` 設定後執行 `/itemlock reload`：
```yaml
update-checker:
  check-on-startup: false
  notify-on-join: false
```

## 設定檔

`config.yml` 主要項目：

| 項目 | 說明 |
| :--- | :--- |
| `deny-drop`、`deny-offhand`、`deny-block-place`、`deny-altar-interact`、`deny-entity-interact` | 全域防護開關（樣本可個別覆蓋） |
| `allow-anvil` | 允許放進鐵砧修理、附魔；改名或被當成材料會被擋下（預設 `false`，樣本可個別覆蓋） |
| `ignore-enchantments` | 比對樣本時忽略附魔（預設 `false`，樣本可個別覆蓋） |
| `ignore-mythicmobs-type` | 比對樣本時忽略 MythicMobs 物品標記 `mythicmobs:type`（預設 `true`） |
| `allow-smithing` | 允許放進鍛造台升級獄髓，升級後仍受保護（預設 `false`，樣本可個別覆蓋） |
| `ignore-unbreakable` | 比對樣本時忽略「無法破壞」（預設 `true`） |
| `hopper.allow-move`、`hopper.allow-pickup` | 漏斗搬運、吸取 |
| `whitelist.storage-blocks` | 可以放入受保護物品的容器方塊（方塊 ID 或 `#標籤`） |
| `whitelist.interact-blocks` | 開啟 `deny-altar-interact` 時仍可右鍵的方塊（門、按鈕等） |
| `drop-protection.prevent-despawn` | 掉落物永不消失 |
| `compatibility.*` | 各相容外掛的放行設定 |
| `feedback.*` | 動作列提示、音效、冷卻 |
| `gui.sounds` | 介面音效 |
| `update-checker.check-on-startup`、`update-checker.notify-on-join` | 版本檢查 |

所有訊息都在 `messages.yml`，變數格式為 `{名稱}`。

---

# Item-lock

Item-lock is an item protection plugin for Paper 1.21+ (including 26.x). Register special items (quest items, custom gear, currency) as templates; they can then only be stored in pure storage containers and cannot be processed, modified, or consumed by anvils, grindstones, furnaces, crafting, or other plugins' menus. Matching is optimized: items whose material has no template cost a single table lookup.

> **Update Checker**: When [HttpHub](https://github.com/clre20/HttpHub) is installed, update checks and admin join notices are handled centrally by HttpHub, so each plugin doesn't open its own connections and background threads.

## Features

- **Template matching**:
  * Indexed by material — most items skip matching entirely
  * Ignores durability damage and anvil repair cost
  * Filled maps match by map_id; everything else (name, lore, enchantments, model data, PDC) must match
  * A template can ignore enchantments when matching (`ignore-enchantments`), so enchanted copies stay protected
  * The MythicMobs item tag (`ignore-mythicmobs-type`) is ignored when matching, so old templates still match items converted to MythicMobs items
  * Unbreakable is ignored when matching (`ignore-unbreakable`), so items made unbreakable later stay protected
  * Skins and hidden tags applied by ItemSkin are ignored
- **Pure storage only**:
  * Chests, trapped chests, double chests, barrels, shulker boxes, ender chests, player inventory
  * Blocks click, shift-click, number-key swap, drag and double-click collect in other menus
  * A template can allow anvils (`allow-anvil`): repair and enchant (e.g. add Mending), but renaming or using the item as the sacrifice is blocked; best combined with `ignore-enchantments`
  * A template can allow smithing tables (`allow-smithing`): upgrade diamond gear to netherite and stay protected by the same template; renaming, trims and using the item as template or material are blocked
- **Chest GUI management**:
  * `/itemlock gui` lists templates; left-click to edit
  * 9 per-template toggles (inherit / force on / force off)
  * Left-click only; delete requires two clicks
  * Template files live in `templates/` and can be grouped into sub-folders
- **World interaction**:
  * Offhand guard (F key, `/geyser offhand`, offhand slot) with automatic return
  * No block placement, no right-clicking machine blocks, no putting into item frames or armor stands; each toggle only covers its own case
  * Protected items can't go into bundles
  * Crafting output is cleared when a protected item is in the grid (stops map duplication)
  * Optional drop prevention; dropped items are immune to fire and explosions, and mobs can't pick them up
  * Protected items about to fall out of the world are given back to the player who dropped them (or sent to the world spawn if they're offline)
- **Hoppers**: separate settings for moving and picking up; moved items only go into hoppers and whitelisted containers, never droppers, furnaces and the like
- **Compatibility**: Shopkeepers, eShulkerBox, AdvancedSpyInventory, Cmail, ItemSkin (skin editor), CustomInvAudit (whitelisted take-out from /ca GUIs)
- **Low resource use**: minimal main-thread work, batched background file writes, update result cached 10 minutes
- **Config & messages**: all text in `messages.yml` (MiniMessage or & codes); missing keys auto-filled on start and reload

## Commands & Permissions

Main command: `/itemlock`.

| Command | Description | Executor | Permission Node | Default |
| :--- | :--- | :--- | :--- | :--- |
| `/itemlock help` | List permitted commands | In-game / Console | `itemlock.help` | OP |
| `/itemlock gui` | Open template list | Player only | `itemlock.list` | OP |
| `/itemlock list` | GUI for players, text in console | In-game / Console | `itemlock.list` | OP |
| `/itemlock edit <name>` | Open template settings | Player only | `itemlock.edit` | OP |
| `/itemlock add <name> [-f]` | Register main-hand item (`-f` overwrites) | Player only | `itemlock.add` | OP |
| `/itemlock remove <name>` | Delete a template | In-game / Console | `itemlock.remove` | OP |
| `/itemlock check` | Check main-hand item | Player only | `itemlock.check` | OP |
| `/itemlock whitelist <storage\|interact> [add\|remove] [block\|#tag]` | View or edit the block whitelists; uses the targeted block when none is given | In-game / Console | `itemlock.whitelist` | OP |
| `/itemlock reload` | Reload config, messages and templates | In-game / Console | `itemlock.reload` | OP |
| `/itemlock version` | Check GitHub for updates | In-game / Console | `itemlock.version` | OP |

> - `itemlock.admin` grants all of the above
> - Players with `itemlock.version` are notified 3 seconds after joining when an update exists
> - Names: letters, digits, `_`, `-`, up to 32 characters

## Usage Examples

### 1. Protect a custom weapon
1. Hold the weapon and run:
```bash
/itemlock add dragon_sword
```
2. From then on this weapon (worn or repaired included) can't go into anvils, grindstones and similar menus.

### 2. Prevent dropping one template
1. Open its settings:
```bash
/itemlock edit dragon_sword
```
2. Left-click "禁止丟出" (No dropping) until it shows force on.
3. The setting is saved within 10 seconds (and on shutdown).

### 3. Disable update checks
Set this in `config.yml`, then run `/itemlock reload`:
```yaml
update-checker:
  check-on-startup: false
  notify-on-join: false
```

## Configuration

Main `config.yml` options:

| Option | Description |
| :--- | :--- |
| `deny-drop`, `deny-offhand`, `deny-block-place`, `deny-altar-interact`, `deny-entity-interact` | Global protection toggles (each template can override them) |
| `allow-anvil` | Allow anvils for repair and enchanting; renaming or sacrificing is blocked (default `false`, per-template override) |
| `ignore-enchantments` | Ignore enchantments when matching templates (default `false`, per-template override) |
| `ignore-mythicmobs-type` | Ignore the MythicMobs item tag `mythicmobs:type` when matching templates (default `true`) |
| `allow-smithing` | Allow netherite upgrades in smithing tables; the result stays protected (default `false`, per-template override) |
| `ignore-unbreakable` | Ignore unbreakable when matching templates (default `true`) |
| `hopper.allow-move`, `hopper.allow-pickup` | Hopper moving and picking up |
| `whitelist.storage-blocks` | Container blocks protected items may go into (block IDs or `#tags`) |
| `whitelist.interact-blocks` | Blocks that can still be right-clicked with `deny-altar-interact` on (doors, buttons, …) |
| `drop-protection.prevent-despawn` | Dropped protected items never despawn |
| `compatibility.*` | What each compatible plugin is allowed to do |
| `feedback.*` | Action bar hints, sounds, cooldown |
| `gui.sounds` | GUI sounds |
| `update-checker.check-on-startup`, `update-checker.notify-on-join` | Update checks |

All messages are in `messages.yml` (`command.*`, `deny.*`, `update.*`, `gui.*`, `console.*`); variables use `{name}`.