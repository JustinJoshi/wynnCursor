# Wynnventory Sorter - Feature Specifications

## Project Overview
An intelligent inventory sorting system for Wynncraft (Minecraft mod) that automatically organizes items based on user-defined rules or AI-powered suggestions. Uses Wynntils' existing item database combined with a Fabric companion mod for perfect item identification and seamless execution.

## Core Architecture

### Component 1: Fabric Companion Mod (Java)
**Purpose**: Bridge between Minecraft and the sorting application

**Responsibilities**:
- Hook into Minecraft inventory system
- Detect when inventory/container is opened
- Read all ItemStack data from slots
- Extract `customModelData` from item components
- Export inventory state to JSON file or local HTTP endpoint
- Listen for sorting commands from Python app
- Execute item swap operations internally (no mouse control)
- Provide feedback on operation success/failure

**Key APIs to Use**:
- Minecraft's Container/Screen system
- ItemStack NBT/Component access
- Fabric lifecycle hooks
- Optional: Wynntils API if available

### Component 2: Python Application
**Purpose**: User interface, sorting logic, and coordination

**Responsibilities**:
- Load and index Wynntils item databases
- Provide GUI for configuration and monitoring
- Apply sorting strategies (rule-based or AI-powered)
- Calculate optimal item arrangements
- Send commands to companion mod
- Display inventory visualization
- Manage sorting profiles

## Detailed Feature List

### Phase 1: Foundation (MVP)

#### 1.1 Data Loading & Indexing
**Description**: Load Wynntils databases and create fast lookup structures

**Features**:
- Parse `dataStaticGear` (2.9MB JSON)
- Parse `dataStaticIngredients` (836KB JSON)
- Build index: `customModelData` → item properties
- Handle malformed data gracefully
- Cache parsed data for fast startup

**Technical Details**:
- Use `orjson` or `msgpack` for fast JSON parsing
- Store index in memory (dict/hashmap)
- ~4000+ items total to index

#### 1.2 Mod Communication Layer
**Description**: Establish communication between mod and Python app

**Features**:
- **Option A**: File-based communication
  - Mod writes inventory state to `/tmp/wynnventory-current.json`
  - Python watches file for changes (using `watchdog`)
  - Python writes commands to `/tmp/wynnventory-commands.json`
  - Mod watches and executes commands

- **Option B**: HTTP-based communication (preferred)
  - Mod runs tiny HTTP server on localhost (e.g., port 25580)
  - Python makes GET request for inventory state
  - Python makes POST request with sorting commands
  - Better error handling and status feedback

**Data Format**:
```json
{
  "containerType": "player_inventory",
  "slots": [
    {
      "index": 0,
      "itemId": "minecraft:leather_leggings",
      "count": 1,
      "customModelData": 8,
      "displayName": "Flummox",
      "nbt": { /* raw NBT if needed */ }
    },
    {
      "index": 1,
      "itemId": "minecraft:air",
      "count": 0,
      "customModelData": null,
      "displayName": null,
      "nbt": null
    }
    // ... all slots
  ]
}
```

**Command Format**:
```json
{
  "action": "swap",
  "commands": [
    {"from": 0, "to": 9},
    {"from": 1, "to": 10},
    {"from": 2, "to": 11}
  ]
}
```

#### 1.3 Basic Sorting Strategies
**Description**: Implement fundamental sorting algorithms

**Built-in Strategies**:

1. **By Rarity**
   - Order: Mythic → Fabled → Legendary → Set → Rare → Unique → Normal
   - Highest rarity items at top

2. **By Type**
   - Group: Weapons → Armor → Accessories → Ingredients → Misc
   - Sub-group by specific type (bow, helmet, ring, etc.)

3. **By Level**
   - Current usable items (player level ≥ item level) at top
   - Future items sorted by level ascending

4. **By Value** (for trading/selling)
   - High emerald value items prioritized
   - Useful for lootrunning

5. **By Build Requirements**
   - Items matching player's build stats at top
   - E.g., strength build → high strength requirement items first

#### 1.4 Inventory Visualization
**Description**: Show current inventory state in GUI

**Features**:
- Grid layout matching Minecraft inventory (9 columns)
- Item icons (from Minecraft textures if available, or colored squares)
- Hover tooltips showing full item stats
- Visual indication of rarity (border colors)
- Empty slots shown clearly
- Update in real-time when mod sends data

#### 1.5 Manual Execution
**Description**: Sort with single button click

**Features**:
- "Sort Now" button
- Select sorting strategy from dropdown
- Progress indicator during execution
- Success/failure notification
- Undo capability (save previous state)

### Phase 2: Advanced Sorting

#### 2.1 Custom Rule Engine
**Description**: User-defined sorting rules with visual editor

**Rule Types**:

1. **Slot Assignment Rules**
   - "All boots go in row 1"
   - "Rings in hotbar slots 7-9"
   - "High-value items in top-left corner"

2. **Conditional Rules**
   - "If agility > 50, put in slots 0-8"
   - "If rarity == legendary AND level ≤ playerLevel, prioritize"
   - "If weaponType == bow, put in specific slot"

3. **Priority Rules**
   - "Equipped build items always in hotbar"
   - "Consumables at bottom"
   - "Quest items in specific area"

**Expression Support**:
```python
# Example rule expressions
item.rarity == "legendary"
item.level <= player.level
item.identifications.walkSpeed > 10
item.requirements.strength > 50
item.type == "weapon" and item.weaponType == "bow"
```

**Visual Rule Editor**:
- Drag and drop interface
- Inventory grid with designated zones
- Click slot → assign rule
- Rule priority ordering
- Test mode (preview without executing)

#### 2.2 Sorting Profiles
**Description**: Save and load different configurations

**Features**:
- Create named profiles ("Combat Setup", "Lootrunning", "Crafting")
- Save current layout as profile
- Quick-switch between profiles
- Export/import profiles (share with friends)
- Profile templates for common builds
- Auto-select profile based on context (optional)

**Profile Contents**:
```json
{
  "name": "Lootrunning Build",
  "description": "Optimized for emerald farming",
  "strategy": "custom",
  "rules": [
    {
      "condition": "item.identifications.emeraldStealing > 0",
      "action": "prioritize",
      "slots": [0, 1, 2]
    }
  ],
  "reserved_slots": [36, 37, 38],  // never touch these
  "created": "2026-02-11T10:00:00Z"
}
```

#### 2.3 Smart Stack Management
**Description**: Automatically combine partial stacks

**Features**:
- Detect identical items in multiple slots
- Combine stacks up to max stack size
- Prioritize combining near-full stacks
- Option to spread items evenly (for trading)
- "Compress inventory" command

### Phase 3: AI-Powered Features

#### 3.1 Natural Language Sorting
**Description**: Use Claude API to understand sorting intent

**Features**:
- Chat interface: "Organize for a strength-based warrior build"
- Claude analyzes request + current inventory
- Generates optimal arrangement
- Explains reasoning
- User can accept, modify, or reject

**Example Interactions**:
```
User: "I'm going lootrunning, organize my inventory"
Claude: "I'll prioritize items with emerald stealing and loot bonus,
        put consumables in easy reach, and keep your combat gear ready.
        [Shows preview] Ready to apply?"

User: "Prepare for a level 90 dungeon as archer"
Claude: "Moving your level 90+ bows and armor to hotbar, putting
        health and mana potions in slots 7-9, organizing backup gear.
        [Shows preview]"
```

#### 3.2 Build Optimizer
**Description**: AI suggests best gear combinations

**Features**:
- Analyze all items in inventory
- Consider player level and class
- Suggest optimal gear set
- Calculate total stats
- Show alternatives
- "Equip recommended build" command

#### 3.3 Learning from Behavior
**Description**: AI learns user preferences over time

**Features**:
- Track manual sorting patterns
- Detect frequently used items
- Learn preferred slot assignments
- Suggest profile refinements
- "Train from current layout" command

### Phase 4: Polish & Extra Features

#### 4.1 Multi-Container Support
**Description**: Sort various container types

**Container Types**:
- Player inventory (27 slots + hotbar)
- Chests (various sizes)
- Bank pages
- Shulker boxes
- Ender chest

**Features**:
- Detect container type automatically
- Adjust sorting strategy per container
- Cross-container organization (move items between containers)
- Bank page management

#### 4.2 Safety & Error Handling
**Description**: Prevent data loss and handle edge cases

**Features**:
- Verify every item move
- Detect if inventory closes mid-sort
- Pause/resume capability
- Undo last N operations
- Backup inventory state before sorting
- Conflict resolution (if items change during sort)
- Dry-run mode (preview without executing)

#### 4.3 Automation
**Description**: Automatic sorting triggers

**Features**:
- Auto-sort on inventory open (optional)
- Auto-sort after loot collection
- Periodic auto-sort (every N minutes)
- Hotkey to trigger sort (global keybind)
- Context-aware sorting (detect activity, apply appropriate profile)

#### 4.4 Analysis & Insights
**Description**: Inventory analytics and suggestions

**Features**:
- "You have 3 duplicate items"
- "5 items below your level (consider selling)"
- "Your build is missing high-DPS weapon"
- Total inventory value (in emeralds)
- Item rarity distribution chart
- Suggest items to trash/sell
- Identify upgradeable gear

#### 4.5 Export & Reporting
**Description**: Share and document inventory

**Features**:
- Export inventory to CSV/Excel
- Generate inventory report (PDF)
- Screenshot current layout
- Share loadout with friends
- Import gear sets from guides/builds

### Phase 5: UI/UX Enhancement

#### 5.1 Main Window
**Components**:
- Inventory grid visualization (center)
- Sorting strategy selector (top)
- Profile manager (left sidebar)
- Quick actions (bottom toolbar)
- Status bar (connection status, last sort time)

#### 5.2 Settings Panel
**Options**:
- Mod connection settings (port, file paths)
- Default sorting strategy
- Auto-sort preferences
- Visual theme (colors, icons)
- Hotkey configuration
- Performance options (update frequency)

#### 5.3 Rule Editor Window
**Features**:
- Visual slot grid
- Rule list with priorities
- Drag-and-drop rule assignment
- Expression editor with syntax highlighting
- Test/preview mode
- Save/load rules

#### 5.4 AI Chat Interface
**Features**:
- Chat input box
- Conversation history
- Preview pane for AI suggestions
- Accept/reject buttons
- "Explain" button for reasoning

#### 5.5 Notifications & Feedback
**Features**:
- Toast notifications (success/error)
- Progress bars for long operations
- Sound effects (optional)
- System tray icon with quick actions
- Status indicators (connected, sorting, idle)

## Technical Stack

### Python Application
**Framework**: PyQt6 (professional GUI)

**Libraries**:
- `orjson` or `msgpack`: Fast JSON parsing
- `watchdog`: File monitoring (if file-based)
- `requests`: HTTP communication (if HTTP-based)
- `anthropic`: Claude API integration
- `pydantic`: Data validation
- `sqlite3`: Local database for profiles/history

### Fabric Mod
**Language**: Java 21+
**Build**: Gradle
**Dependencies**:
- Fabric API
- Fabric Loader
- Optional: Wynntils API (if available)

### Communication Protocol
**Preferred**: HTTP REST API
- Mod: HTTP server on localhost:25580
- Python: HTTP client
- JSON payloads
- WebSocket for real-time updates (optional)

## Development Priorities

### Must Have (MVP):
1. Data loading and indexing
2. Mod communication (basic)
3. Simple sorting strategies (rarity, type)
4. Basic GUI with inventory view
5. Manual sort execution

### Should Have:
1. Custom rule engine
2. Profile system
3. Undo capability
4. Multi-container support
5. Safety checks

### Nice to Have:
1. AI-powered sorting
2. Build optimizer
3. Auto-sort automation
4. Analytics and insights
5. Export features

## Success Criteria

**MVP Success**:
- ✅ Can detect and display current inventory
- ✅ Can sort by 2+ basic strategies
- ✅ Executes sorts reliably without item loss
- ✅ Works on Arch Linux with Fabric + Wynntils

**Full Success**:
- ✅ All Phase 1-2 features working
- ✅ User can create custom rules
- ✅ Profile system functional
- ✅ No bugs causing item loss or duplication
- ✅ Fast execution (< 1 second for full inventory sort)

**Stretch Goals**:
- ✅ AI integration working well
- ✅ Build optimizer provides useful suggestions
- ✅ Auto-sort is reliable and non-intrusive
- ✅ Community adoption (shared profiles)

## Non-Goals (Out of Scope)

- ❌ Automatic trading/buying/selling
- ❌ Combat assistance or automation
- ❌ Quest automation
- ❌ Movement automation
- ❌ Modifying Wynntils itself
- ❌ Server-side modifications
- ❌ Cheating or unfair advantages
- ❌ Cross-platform support (focus on Linux first)

## Future Possibilities

- Cloud sync for profiles
- Web dashboard
- Mobile app for viewing inventory
- Integration with Wynncraft wikis/databases
- Marketplace for sharing profiles
- Advanced analytics and recommendations
- Multi-character management
