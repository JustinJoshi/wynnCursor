#!/usr/bin/env python3
"""
Wynnventory proxy - Claude-powered inventory sorting for Wynncraft.
Run this before opening Minecraft. The mod connects to localhost:25580.
"""

import sys
from pathlib import Path

# Add src to path
sys.path.insert(0, str(Path(__file__).parent))

from src.server import main

if __name__ == "__main__":
    main()
