# Wynnventory Sorter - Cursor Agent Build Prompt

## Project Mission
Build an intelligent inventory sorting system for Wynncraft (Minecraft modded server) that uses Wynntils' item database combined with a custom Fabric mod to automatically organize player inventory based on configurable rules or AI suggestions.

## Context Documents

You have been provided with two critical knowledge documents:

1. **WYNNTILS_DATA_KNOWLEDGE.md** - Complete technical knowledge about:
   - Wynntils directory structure and data locations
   - Item database formats (dataStaticGear, dataStaticIngredients)
   - Item matching strategy using customModelData
   - Player storage structure
   - Technical constraints (Arch Linux, Fabric, Wayland/X11)
   - Recommended architecture (Fabric mod + Python app)

2. **FEATURE_SPECIFICATIONS.md** - Detailed feature requirements:
   - Complete feature list organized by development phases
   - UI/UX specifications
   - Technical stack recommendations
   - Success criteria and priorities

## Your Objective

Design and implement a production-ready application following these specifications. You should:

1. **Read and internalize both knowledge documents thoroughly**
2. **Design the complete architecture** before writing code
3. **Implement features incrementally** starting with MVP
4. **Make informed technical decisions** based on the constraints
5. **Write clean, maintainable, well-documented code**

## Key Technical Decisions You Must Make

### 1. Communication Method
Choose between:
- **Option A**: File-based (mod writes JSON, Python watches files)
- **Option B**: HTTP-based (mod runs HTTP server, Python makes requests)

**Recommendation**: HTTP-based for better error handling and status feedback.

### 2. Mod Implementation Approach
Decide how to hook into Minecraft/Wynntils:
- Direct Container/Screen hooks
- Event listeners
- Mixin injection (advanced)
- Check if Wynntils exposes any API we can use

### 3. Data Indexing Strategy
How to efficiently load and query 2.9MB item database:
- In-memory dictionary indexed by customModelData
- SQLite database for complex queries
- Hybrid approach

### 4. GUI Framework
Confirm or change recommendation:
- PyQt6 (recommended - professional, feature-rich)
- Tkinter (simpler, built-in)
- Dear PyGui (game-oriented)

## Development Phases

### Phase 1: Foundation (Start Here)
**Goal**: Get basic sorting working end-to-end

**Deliverables**:
1. Python script that loads and indexes Wynntils databases
2. Basic Fabric mod that can read inventory and export to JSON
3. Communication layer between mod and Python
4. Simple sorting algorithm (e.g., by rarity)
5. Proof of concept: Successfully sort inventory once

**Success Criteria**:
- ✅ Can load 4000+ items from databases
- ✅ Mod can detect inventory opening
- ✅ Python receives inventory state with customModelData
- ✅ Items are matched to database correctly
- ✅ Sort commands are executed without item loss

### Phase 2: Core Features
**Goal**: Make it usable for daily play

**Deliverables**:
1. GUI with inventory visualization
2. Multiple sorting strategies
3. Manual sort button
4. Profile save/load system
5. Basic error handling

### Phase 3: Advanced Features
**Goal**: Add power-user features

**Deliverables**:
1. Custom rule engine
2. Visual rule editor
3. AI integration (Claude API)
4. Build optimizer

### Phase 4: Polish
**Goal**: Production-ready release

**Deliverables**:
1. Comprehensive error handling
2. Settings panel
3. Auto-sort automation
4. Documentation

## Critical Implementation Notes

### For the Fabric Mod:

**Must Do**:
- Detect when any container (inventory, chest, bank) is opened
- Read ItemStack data from all slots
- Extract `customModelData` from item components (not NBT - use modern component system)
- Implement safe item swapping (validate before move)
- Provide operation status feedback

**Key APIs** (Minecraft 1.21.11):
```java
// Modern component access (not NBT)
ItemStack stack = slot.getStack();
ComponentMap components = stack.getComponents();
CustomModelData cmd = components.get(DataComponentTypes.CUSTOM_MODEL_DATA);

// Get custom model data value
if (cmd != null) {
    List<Float> floats = cmd.floats();
    int modelData = (int) floats.get(0);
}
```

**Inventory Access**:
```java
// Player inventory
PlayerScreenHandler handler = player.currentScreenHandler;
for (int i = 0; i < handler.slots.size(); i++) {
    Slot slot = handler.slots.get(i);
    ItemStack stack = slot.getStack();
    // Process stack
}

// Item swapping
handler.onSlotClick(fromSlot, 0, SlotActionType.PICKUP, player);
handler.onSlotClick(toSlot, 0, SlotActionType.PICKUP, player);
handler.onSlotClick(fromSlot, 0, SlotActionType.PICKUP, player);
```

### For the Python Application:

**Must Do**:
- Load JSON databases efficiently (use orjson for speed)
- Build O(1) lookup: customModelData → item properties
- Implement sorting algorithms as pure functions
- Validate all data before sending to mod
- Handle connection errors gracefully

**Example Data Loading**:
```python
import orjson
from pathlib import Path
from typing import Dict

class ItemDatabase:
    def __init__(self, wynntils_path: Path):
        self.gear: Dict[int, dict] = {}
        self.ingredients: Dict[int, dict] = {}
        self._load_databases(wynntils_path)
    
    def _load_databases(self, path: Path):
        # Load gear database
        gear_file = path / "cache" / "dataStaticGear"
        with open(gear_file, 'rb') as f:
            data = orjson.loads(f.read())
            for item_name, item_data in data.items():
                cmd = item_data.get("icon", {}).get("value", {}) \
                              .get("customModelData", {}) \
                              .get("rangeDispatch", [None])[0]
                if cmd:
                    self.gear[cmd] = item_data
        
        # Similar for ingredients
    
    def lookup(self, custom_model_data: int) -> dict:
        return self.gear.get(custom_model_data) or \
               self.ingredients.get(custom_model_data)
```

### Communication Protocol Example:

**Inventory State** (Mod → Python):
```json
{
  "timestamp": "2026-02-11T16:00:00Z",
  "containerType": "player_inventory",
  "containerSize": 36,
  "playerLevel": 96,
  "playerClass": "archer",
  "slots": [
    {
      "index": 0,
      "minecraftId": "minecraft:leather_leggings",
      "count": 1,
      "customModelData": 8,
      "displayName": "Flummox"
    },
    {
      "index": 1,
      "minecraftId": "minecraft:air",
      "count": 0,
      "customModelData": null,
      "displayName": null
    }
    // ... remaining slots
  ]
}
```

**Sort Commands** (Python → Mod):
```json
{
  "action": "sort",
  "commands": [
    {"type": "swap", "from": 0, "to": 9},
    {"type": "swap", "from": 1, "to": 10}
  ],
  "verify": true  // mod should verify each move
}
```

## Testing Strategy

### Unit Tests:
- Item database loading and indexing
- Sorting algorithm correctness
- Rule evaluation engine
- Profile serialization

### Integration Tests:
- Mod communication layer
- End-to-end sorting workflow
- Error recovery scenarios

### Manual Testing:
- Test in actual Minecraft with Wynncraft
- Various container types
- Edge cases (empty inventory, full inventory, etc.)
- Performance with large inventories

## Code Organization

### Suggested Structure:

```
wynnventory/
├── mod/                          # Fabric mod (Java)
│   ├── src/main/java/com/wynnventory/
│   │   ├── WynnventoryMod.java
│   │   ├── InventoryReader.java
│   │   ├── ItemSwapper.java
│   │   └── CommunicationServer.java
│   ├── src/main/resources/
│   │   └── fabric.mod.json
│   └── build.gradle
│
├── app/                          # Python application
│   ├── src/
│   │   ├── core/
│   │   │   ├── database.py       # Item database loading
│   │   │   ├── matcher.py        # Item matching logic
│   │   │   └── communication.py  # Mod communication
│   │   ├── sorting/
│   │   │   ├── strategies.py     # Built-in strategies
│   │   │   ├── rules.py          # Rule engine
│   │   │   └── optimizer.py      # Optimization algorithms
│   │   ├── gui/
│   │   │   ├── main_window.py
│   │   │   ├── inventory_view.py
│   │   │   └── rule_editor.py
│   │   ├── ai/
│   │   │   └── claude_client.py  # AI integration
│   │   └── utils/
│   │       ├── config.py
│   │       └── profiles.py
│   ├── tests/
│   └── requirements.txt
│
├── docs/
│   ├── WYNNTILS_DATA_KNOWLEDGE.md
│   ├── FEATURE_SPECIFICATIONS.md
│   └── API.md
│
└── README.md
```

## Quality Standards

**Code Quality**:
- Follow language conventions (PEP 8 for Python, Java conventions)
- Comprehensive error handling
- Logging at appropriate levels
- Type hints (Python) and proper typing (Java)
- Documentation for public APIs

**Performance**:
- Database loading < 2 seconds
- Item lookup < 1ms
- Full inventory sort < 1 second
- GUI remains responsive during operations

**Reliability**:
- No item duplication or loss
- Graceful degradation on errors
- Recovery from connection loss
- Validation of all operations

## Getting Started

1. **Read both knowledge documents completely**
2. **Design the architecture** - make key technical decisions
3. **Set up development environment**:
   - Python 3.11+ with PyQt6
   - JDK 21+ for Fabric development
   - Gradle for mod building
4. **Start with Phase 1 MVP**:
   - Begin with Python database loader
   - Then create minimal Fabric mod
   - Establish communication
   - Implement one sorting algorithm
   - Test end-to-end
5. **Iterate from there**

## Questions to Consider

As you implement, think about:
- How to handle network latency between mod and app?
- What if inventory changes while sorting?
- How to prevent conflicting sort operations?
- How to make the system extensible for new features?
- What configuration options should be exposed to users?
- How to make error messages helpful and actionable?

## Success Metrics

**You'll know you've succeeded when**:
- A user can click "Sort" and their inventory is organized correctly
- The system handles errors without losing items
- The code is maintainable and well-documented
- Performance is excellent (< 1 second sorts)
- The GUI is intuitive and responsive

## Final Notes

- **Prioritize correctness over features** - item loss is unacceptable
- **Test incrementally** - don't build everything before testing
- **Ask questions** - if anything in the knowledge docs is unclear
- **Document decisions** - explain why you chose specific approaches
- **Think about the user** - make it easy to use and understand

Now, analyze the requirements, design the system, and begin implementation. Start with Phase 1 MVP and build from there. Good luck!
