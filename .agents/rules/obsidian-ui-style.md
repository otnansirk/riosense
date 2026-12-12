---
trigger: always_on
---

# RioSense Obsidian Settings & HUD UI Design Rules

When adding or editing UI controls in **RioSense Settings** (`SettingsSplitView.kt` and related panes) or **Dashboard / Live Map HUD indicators & overlays** (`LiveRoadMapBackdrop.kt`, `DynamicIsland.kt`, etc.), always strictly follow the native Obsidian design system:

1. **Reuse Shared Obsidian Components (`ObsidianControls.kt` & `SettingsSplitView.kt`)**:
   - Always use `ObsidianToggle`, `ObsidianSegmentedRow`, `ObsidianSegment`, `ObsidianSegmentBox`, `ObsidianTextAction`, and `ObsidianActiveBadge` from `ui/components/ObsidianControls.kt`.
   - Always place settings items inside `SettingsSectionGroup` -> `SettingsInsetCard` using `SettingsRowShell`, `SettingsNavRow`, and `SettingsHairlineDivider`.

2. **Forbidden Custom Option & Indicator Styles**:
   - Never invent custom rounded-pill chips (`RoundedCornerShape(999.dp)`), colored status dots (`CircleShape` inside option buttons or HUD location/POI pills), rainbow/neon accent fills, or custom colored borders (`Modifier.border(...)`) in Settings or Live Map HUD pills.
   - Multi-select or single-select option groups in Settings must use `ObsidianSegmentedRow` + `ObsidianSegment` (or `ObsidianSegmentBox` for icon/logo segments).
   - Dashboard / Live Map HUD pills and map pins must stay borderless monochrome Obsidian (`ObsidianColors.ObsidianPanel` surface, calm steel map pin rim, crisp monochrome vector `Canvas` icon, `ObsidianColors.PureSilver` / `ObsidianColors.ChampagneAccent` text — zero dots, zero neon rings/borders).

3. **Consistent Layout, Spacing & Typography**:
   - Inside `SettingsInsetCard`, do not add extra horizontal padding (because `SettingsInsetCard` already applies `padding(horizontal = 14.dp, vertical = 4.dp)`). Use `padding(vertical = 10.dp)` to stay flush-aligned with `SettingsRowShell`.
   - Settings row/group labels must use `fontSize = 11.5.sp`, `color = ObsidianColors.PureSilver`, and `fontWeight = FontWeight.Medium`.

4. **Strict Obsidian Selected / Unselected Palette**:
   - Selected / Active state: `ObsidianSelectedColor` (`ObsidianColors.ChampagneAccent`, soft brushed steel — zero night glare) with `ObsidianColors.DeepObsidian` text or knob.
   - Unselected / Off state: `ObsidianTrackColor` (`ObsidianColors.DarkGreyButton`) with `ObsidianColors.MutedSilver` text or `ObsidianColors.DimSilver` knob.
