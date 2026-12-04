# BBS Cubed

> An enhancement plugin for [BBSFS](https://github.com/Wemppy4/bbs-fs)
>
> BBS 2.7 remains the default build. BBS 2.8 uses a separate build for Minecraft 1.20.1. See the [build and compatibility notes](docs/BUILD_COMPATIBILITY.md) for dependencies and verification status.

**[English]** | [简体中文](README.md)

<div>
  <img src="docs/AAA.png" width="1000">
</div>

## Installation and Development

| BBSFS | Minecraft | Cubed build |
| --- | --- | --- |
| 2.7 | 1.20.1–1.20.4 | Default 1.20.x JAR, including Model Morph. |
| 2.7 | 1.21.11 | Experimental JAR for Java 21. Model Morph and AAA particle rendering are currently available on 1.20.x only. |
| 2.8-1.20.1 | 1.20.1 | Use the JAR whose filename ends in `.bbs2.8.jar`. |

BBS 2.8 exposes model presets in the Rig panel. Cubed supports auto-save for Rig presets and uses the new keyframe editing, hotbar, and video export APIs. Existing films can open in BBS 2.8, and legacy main-hand and hotbar item transforms migrate with the hotbar track. Interpolation between keyframes can differ when multiple slots have interleaved nonlinear transform keys.

To start a development client, choose **Minecraft Client 1.20.1 (BBS 2.8)** in IntelliJ IDEA. Build commands, dependency paths, and the separate Gradle cache option are documented in the [build and compatibility notes](docs/BUILD_COMPATIBILITY.md#bbs-28-构建与启动).

## Feature Overview

### Configurable Options

| Feature                      | Default | Description                                                                                                                                                                                                                    |
| ---------------------------- | ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **BBS Enhancements**         |         |                                                                                                                                                                                                                                |
| Chinese keyframe track names | Off     | Displays keyframe editor track names in Chinese. Translations can be added/modified via the language file `bbspp.keyframe.*`, with a hardcoded table as fallback                                                                |
| Auto-switch to spectator in editor | Off | Switches to spectator mode when the film editor opens and restores the previous mode when it closes. After an unexpected exit, restoration is attempted when you rejoin the original single-player save. |
| Disallow negative keyframes  | Off     | Prevents dragging or adding keyframes before 0 seconds in the keyframe editor                                                                                                                                                   |
| Shift directly selects parent | Off    | Holding Shift and clicking a model part in the replay or model editor selects the parent bone directly, skipping the hierarchy menu                                                                                            |
| Pose bone tree list          | Off     | Indents the pose editor bone list by parent-child hierarchy with tree connector lines; search results remain flat                                                                                                             |
| First-person view sway       | Off     | Restores the vanilla walking view sway while playing first-person replay                                                                                                                                                        |
| New disguise interface layout | Off    | Uses the new two-column disguise layout; when off, the original vertical layout is used                                                                                                                                        |
| New movie library interface  | Off     | Replaces the movie panel home with shortcuts + root column + expanding child columns; supports double-click, drag to move, search, and sorting |
| Reverse timeline scroll direction | Off | Reverses scroll-wheel timeline direction in the movie editor, including Ctrl+scroll (playhead), Alt+scroll (selected keyframes/clips), and Alt+horizontal-scroll                                                                 |
| Shader control button        | Off     | Adds a button in the movie editor: left-click toggles shaders, right-click opens the shader picker                                                                                                                            |
| New shader curve selection UI | Off    | When adding shader curves in curve clips, uses a categorized UI based on shader settings; when off, uses the vanilla flat list                                                                                                |
| Blockbench executable path   | Empty   | Path to Blockbench.exe, used when opening user models from the disguise panel                                                                                                                                                  |
| Prefer .bbmodel              | On      | Right-click opens the `.bbmodel` project when present; otherwise opens `.geo.json`                                                                                                                                             |
| Keyframe layout deep lock    | Off     | When the keyframe editor layout is locked, the width splitter between track names and tracks is also hidden, preventing width adjustment                                                                                     |
| World playback applies shader curves | Off | While playing movies in-world via right Ctrl, sun/weather/sky-color and Iris shader pack parameters from curve clips also take effect                                                                                        |
| Allow dragging to extend clip tracks | Off | Dragging a clip above the top of the timeline no longer restricts track hierarchy, allowing additional tracks like vanilla BBS                                                                                                 |
| Use BBS Cubed dedicated clipboard | Off  | BBS-specific copy data (replay, keyframes, form, transforms) stays inside BBS Cubed and is not written to the system clipboard                                                                                                |
| Alt+scroll timeline behavior | Default  | Behavior of Alt+scroll in the keyframe view when no keyframe is selected                                                                                                                                                       |
| IK target cycle constraint   | On      | When on (vanilla behavior), IK targets cannot be bones on the same IK chain (prevents cycles). When off, chain bones may be selected as IK targets; solver results may be unstable, use at your own risk                         |
| **Item Spray**               |         |                                                                                                                                                                                                                                |
| Skip off-screen rendering    | On      | Item spray particles skip rendering when outside the player's view, reducing frame-rate pressure with large particle counts                                                                                                   |
| Max render distance          | 0       | Item spray particles beyond this distance skip rendering; 0 follows the client render distance automatically                                                                                                                   |
| Max render count per frame   | 1024    | Maximum item spray particles drawn per frame; 0 disables the limit                                                                                                                                                             |
| IRL shadow max item count    | 1024    | Maximum item spray particles participating in IRLights light shadows; 0 disables item spray shadow                                                                                                                              |
| **Performance Optimization** |         |                                                                                                                                                                                                                                |
| Model block render distance  | 0       | Vanilla defaults to 512 blocks. Lowering this reduces rendering and picking overhead for distant model blocks; 0 uses the vanilla default                                                                                     |
| **Pose & Animation**         |         |                                                                                                                                                                                                                                |
| Transform translate step     | 0.062   | How much the translate row in the transform UI changes per arrow click or Ctrl+drag; the vanilla default is roughly 1/16 of a block                                                                                          |
| Transform scale step         | 0.25    | How much the scale row changes per arrow click or Ctrl+drag (same as vanilla)                                                                                                                                                  |
| Transform rotate step        | 15      | How much the euler rotation row changes, in degrees; the quaternion rotation row is unaffected                                                                                                                                |
| Transform pivot step         | 0.062   | How much the pivot row added by BBS Cubed changes per arrow click or Ctrl+drag; the vanilla default is roughly 1/16 of a block                                                                                                  |
| **Gizmo Modifications**      |         |                                                                                                                                                                                                                                |
| T-key Cycle                  | Off     | When enabled, Gizmo defaults to translate mode. Press G/S/R to switch to that mode, press again to restore the previous mode. Press T to cycle translate → scale → rotate                                                  |
| Keep Original G/S/R          | Off     | When enabled, pressing G/S/R a second time does not restore the previous mode, keeping vanilla BBS direct-switch behavior                                                                                                    |

### New Movie Library

When "New movie library interface" is enabled, the movie panel home is replaced by a library workspace:

- **Shortcuts**: the leftmost column pins frequently used folders. Right-click a folder and choose "Pin to Shortcuts"; click a shortcut to jump to it
- **Root column**: the column next to the shortcuts is always the root folder, where movies can be created directly
- **Expand to the right**: clicking a folder adds a child column to the right, and this can continue indefinitely; when columns exceed the available width they all shrink proportionally, and horizontal scrolling starts only after reaching the minimum width
- **Column contents**: subfolders on top, direct movies below, with a "+ Create Film" footer. Drag a movie onto any folder row or column to move it
- **Interaction**: single-click selects, double-click opens; the context menu supports create, rename, delete, and pin; search and name sorting stay at the top
- Disabling the option restores BBS's original movie selection interface

### Film Selection and Statistics Preview

The native BBS and Cubed film libraries both support multiple selection. Hold `Ctrl` and click to add or remove films, or hold `Shift` and click to select a range in the current list. Filtering, sorting, and switching folders within the same world retain valid selections. A regular click opens the film and keeps the selection for export.

Select at least two films, right-click one of them, and click **Export film pack** in the menu toolbar. The preview lists selected and related films, camera clips, replays, keyframes, and timeline markers. It also shows model and file counts and the estimated size before compression.

**By resource** groups ordinary resources by ID. Hover over a resource to see where it is used, or hover over a plugin ID to see the model IDs used from that plugin. The Minecraft row shows the current game version and has no tooltip. The preview also lists external and missing dependencies.

Enter a suggested filename in **Film pack name**, then click **Save as…** to package native BBS films and local assets into a ZIP. Leave the name blank to use `film-pack.zip`. Available export options are selected by default and can be turned off individually.

Film packs can bundle local media referenced by image and video clips and replay forms, along with the BBS asset structures and save-local `generated/` structures referenced by structure forms. Import restores those assets at their original paths.

- Enable **Export with current world** and confirm to save and quit the current single-player world. The ZIP includes its dimensions, terrain, entities, data packs, and player data. The snapshot skips the original film library, lock files, temporary files, and the `voxy/` cache directory at the root of the save. The Voxy cache stays in the original save.
- Enable **Also export a model pack** to create a separate ZIP ending in `-models.zip` in the same folder. When exporting from an imported world, Cubed looks for each model in the world first, then in BBS’s global assets folder.
- Enable **Also export a particle pack** to save exportable presets used by selected and related films in a separate `-particles.zip` in the same folder. The resource preview marks missing or unreadable presets.

### Asset Import from the Title Screen

When BBS Plugins Menu shares the title screen entry, hover over the BBS icon or focus it with the keyboard to reveal Plugins Menu and Asset Import. When Asset Import appears on its own, click the download icon to the left of Realms, directly above the language button. Hover over an icon to see its name.

Open **BBS Asset Import** and click **Add ZIP files**. The list on the right shows each pack type in gray after the filename, with a blue stripe for film packs, green for model packs, and orange for particle packs. Select a pack to preview it and choose what to install. **Import all** processes every pack on the list in full.

The film pack preview selects all main and related films by default. Toggle films individually or use the checkbox icon to select or clear them all. Choose a local save to install the selected films and bundled assets. Films already present at the same relative path are kept, and the results show how many films were added and skipped when there are duplicates.

If the pack contains a compatible world snapshot, the last row of the world list offers **Use the world in the film pack**. Confirm this choice to install the selected films and bundled assets into a separate save you can open from **Singleplayer**.

### Movie Editor Timeline Lock

- **Right-click lock**: right-click the editor icons in the top bar to lock or unlock a timeline; locked icons are dimmed
- **Hotkey-only restriction**: locking does not disable the editor — locked modes remain selectable by clicking their icon; the `·` editor-cycle hotkey only visits unlocked modes
- **Per-movie state**: lock state is saved with the movie (not in global config) and restored after switching movies or restarting, with at least one mode always left unlocked
- **POV support**: with BBS-POV installed, the POV editor participates in locking and supports the same right-click "Convert to mini window / Restore" flow as camera and replay

### AAA Particles

> Prerequisites: requires `aaa_particles-2.2.x` + `architectury`; the feature auto-disables if they are not installed.

- Adds AAA particle disguise; particle files must be placed under `assets/effeks/`
- Triggers: drive `trigger0-3` from form keyframes; `/bbsplusplus aaa_particle trigger <x> <y> <z> <0-3>` fires through the local client in singleplayer / integrated servers (remote servers do not load this mod, so the command is unavailable)
- Known limitations:
  - The feature has passed basic stability testing (no crashes); non-crash issues are not maintained further
  - If the game crashes after loading particles, try re-exporting them with a newer version of Effekseer

### Item Spray

<div>
  <img src="docs/img.png" width="1000">
</div>

- The item spray form supports cone, plane and sphere emitters, with controls for the item, count, frequency, lifetime, range, speed, spread, orientation, rotation, scale and colour. Gravity, collisions, camera-facing items and emitter guides are optional.
- On 1.21.11, item spray remains visible after closing the model block editor. Realtime mode emits from the emitter's world position. Deterministic mode reproduces the spray at the same seed and simulation time.

### Particle Plus

- **Particle morph**: assign a form to a particle to replace the vanilla textured billboard and draw it per particle; optional static space, camera facing modes (rotate / look-at) that keep the cross-section aimed at the camera, and the particle's own texture scale and form scale are honoured
- **Collision appearance and tinting**: swap a particle to a chosen appearance once it hits a block or an entity, or tint it by the collision result
- **Additive material**: the particle material list gains an "Additive" entry that blends additively. On 1.21.11 this is backed by a dedicated render pipeline; if the pipeline cannot be created, rendering falls back to the regular particle layer and only the additive look is lost
- **Save as**: duplicate the current scheme into a new file from the particle editor and keep editing the copy
- **Undo**: on 1.20.1 the mod provides snapshot undo — continuous edits are merged by a 300 ms debounce into one entry, with `Ctrl+Z` / `Ctrl+Y` and a history panel; on 1.21.11 the panel's built-in undo is used instead, and the two never stack

### Pose Frame Enhancements

- Multi-select paste for pose frames
- Bone parameter brush: copies parameters from one bone to another
- Modified-bone indicator: modified bones show an orange diamond marker
- Skip current-frame bone key value: hover over the right edge of a bone name and click the diamond to toggle. Skipping retains the bone's parameters on the current frame but animation interpolation ignores them, blending directly between the surrounding valid pose frames; a gray hatched diamond indicates a skipped bone
- Tree bone list ported from FS 2.5 with optimized rendering; off by default

### Enchant Glint

- Adds an "Enchant Glint" section to the pose editor for the selected bone. The section is always shown and is no longer gated by a mod setting.
- In the film editor, the keyframe inspector for limb tracks also provides an Enchant Glint section for per-bone adjustments; in the pose track keyframe inspector, the section applies to the selected bone.
- Supports custom color and alpha, flow speed (0–4×) and brightness (0–4×); right-click applies the settings to child bones.
- With shaders off, the mod's built-in shader draws the glint. With Iris shaders on, the pack's glint program draws it instead. Both paths share the same phase, so flow speed stays consistent.
- If the pack has no `gbuffers_armor_glint`, Iris falls back to `gbuffers_textured`; the final look depends on the pack.
- Compatibility: if another mod already registers `bbs:cinematic` (e.g. BBS Lezy / Better Camera Perspective), this mod does not override that clip and the cinematic effect is provided by the other mod.

### Structure & Destruction Wand Enhancements

> Shader-curve features are merged from the `tools` plugin by "卫巾纸薄"; the structure disguise itself ships with BBS 2.7.

- BBS 2.7 already includes the structure wand and structure disguise
- This mod adds selection interaction, hints and sounds for the VFX / Xavin destruction wand (requires the corresponding plugin)

### Video Disguise

> Prerequisite: requires `MediaPlayer-BBS`; the feature auto-disables otherwise. Windows x64 only.

- Place video files under `<game directory>/config/bbs/assets/video/` (.mp4 / .mov / .mkv / .webm / .avi / .m4v). The folder can be opened from the "Select Video" panel in the disguise editor
- Compatibility: `MediaPlayer-BBS 1.0.1` has a crash defect in its native timeline frame-seeking API; BBS Cubed automatically disables frame seeking and falls back to continuous decoding. `MediaPlayer-BBS 1.0.2+` enables frame seeking automatically for sample-accurate seeking while dragging the playhead. Bump the version to 1.0.2 or higher when publishing the fixed build

### Texture Tweening

<div>
  <img src="docs/img_1.png" width="1000">
</div>

- Smooth transitions between texture keyframes, with three modes:
  - **Color**: interpolates colors between two textures by progress
  - **Pixel dissolve**: pixels dissolve in random blocks to the next texture
  - **Dissipate**: dissipates block by block outward from the spread origin
- Dissipate mode supports "dissipate reverse" (fade back from transparent) and "dissipate flash" (show a flash color before becoming transparent, with custom color and LabPBR emission)
- Adjustable pixel block size, spread strength, flash color, and PBR emission brightness
- Built-in 3D spread-origin picker: right-click the model surface to pick the origin; left-drag rotates, middle-drag pans, Ctrl+scroll zooms; X/Y/Z can also be numeric fine-tuned
- Automatically migrates legacy BBSPPP texture tween keyframe data

### Model Outlines

- Outline settings live in a collapsible "Outline" section below the "PBR" section in the pose editor and are configured per bone. Expand it to enable an outline for the current bone and adjust its color, width, emission, face culling and "non-outlined block size".
- In the film editor, the keyframe inspector for limb tracks also provides an "Outline" section for configuring outlines per bone directly on the film timeline.
- Like PBR and Enchant Glint, outline values are stored in bone pose data, support keyframe interpolation and are no longer written to the model's `config.json`.
- Only the outer edge of each bone's silhouette is drawn: transparent texture areas produce no outline, welded faces are skipped automatically, and small decorative blocks fully enclosed by larger blocks can be filtered out with "non-outlined block size".
- "Non-outlined block size" is measured in model pixels; `0` disables filtering. Width is measured in quarter model pixels, so `4` is roughly one model pixel.
- Right-click the outline toggle, the color, face culling or any parameter slider and choose "Apply to child bones" to spread the setting to all descendants of the bone.
- A full-width "Apply All to Children" button sits right above "Outline": one click copies both layers of the current bone's outline (colors, gradients, widths, emission, face culling, per-face colors and gradients) onto every child bone, instead of right-clicking item by item.
- "Emission" drives the LabPBR emissive channel: `0` emits nothing, and `1`–`254` ramp linearly along that channel. It requires Iris plus a shader pack that declares the `normals` / `specular` samplers; otherwise the outline is still a solid shell, just without emission.
- "Face Culling" is enabled by default. Turning it off draws the shell double-sided, so flat planes and decals keep their outline from every angle, at the cost of twice the vertices.
- The layers are independent: the solid shell always contains every outlined bone, and emission only adds brightness on top of it without changing the silhouette or the base color.
- The "Outline Overlay" toggle sits on the last row of the Outline section. Enabling it wraps a second outline around the current one and opens an "Overlay Outline" section below with the exact same controls: the two layers keep independent color, width, emission, face culling and per-face colors, and neither overrides the other. The second layer's width means "how much further out to extend" and defaults to `4` (one model pixel); shells are drawn widest first so the inner ring always covers the middle of the wider one, forming a double ring.
- Each section ends with a collapsible "Advanced" subsection that colors the front / right / back / left / top / bottom faces individually. Faces that were never set follow the layer color, and "Follow Main Colour" hands all six back in one click. Face colors are picked as whole blocks and never interpolated, so keyframes cannot blend into colors nobody chose.
- Per-face colors drive both the shell itself and the emission layer: the LabPBR pass is batched per face color, so a shader pack no longer repaints all six faces with the layer color.
- Every face swatch in the Advanced subsection has an "Apply to child bones" context entry; "Follow Main Colour" offers the same single entry on its own right-click menu (hands all six back on every child).
- The mode icon in the colour row's icon group switches between solid and gradient. Solid mode shows only that icon next to the swatch; turning the gradient on seeds both stops with the current colour, so the look does not change until the strip is edited, adds the "apply to child bones" icon on the left, and turns the swatch slot into a direction button pinned to the swatch's left edge so the three icons sit next to each other. A gradient strip expands below the colour row, with a wider gap to the stop swatch on its left.
- The swatch at the left of the strip edits the selected stop; drag a stop to move it, or right-click the strip to add or remove stops (at least one remains). Stop positions and colours are saved with the bone pose and written to keyframes.
- Main-colour gradients project along the screen: vertical follows the screen's up axis and horizontal its right axis, normalised over the model's bounding box extent on that axis, so the rim reads as one continuous ramp from any angle instead of flattening into a solid band when the camera looks down a model axis; the shell is rebaked as the camera turns. Per-face gradients keep using each face's own horizontal / vertical axes — X / Y on the front, back, left and right faces, X / Z on the top and bottom — so a ramp keeps its orientation on that face when the model turns.
- Precedence is "face gradient > face colour > main gradient > main colour": a face with its own gradient or colour stops following the main gradient, while unset faces keep following the layer.
- The "Apply to child bones" icon on the left of the colour row (gradient mode only) copies the current gradient to every child bone and clears any leftover ramp so the children do not keep showing the old one; in solid mode the same action is available from the swatch's right-click menu.
- "Follow Main Colour" also clears the six face gradients.
- On 1.21.11, solid and gradient outlines and depth write-back are supported, while LabPBR emission is still being adapted.
- The "Enchant Glint" section below the same panel has also been merged into a collapsible section with the glint toggle, color, flow speed and brightness, so both can be managed together.
- Migration note: outlines no longer read the legacy outline keys in the model's `config.json`; existing projects must re-enable them per bone in the pose editor, and "Apply to child bones" can be used to spread them quickly.

### UV Transform

- The model form editor provides a collapsible UV Transform section at the bottom for texture offset and scale.
- UV is a form-level property, independent of individual bones and their keyframes; the film pose and limb track inspectors do not expose this section.
- On 1.20.1 / 1.20.4 the transform is applied in both the model shader and the built-in Enchant Glint shader, so UV adjustments keep working with glint enabled.

### CML Features (merged from bbs_snow)

> All features of the original `bbs_snow` plugin have been merged into BBS Cubed. The mod ID is unified as `bbsplusplus` with resource namespace `bbspp`. After installing this mod, bbs_snow need not be installed separately.

- **Fluid simulation** supports water drops, full oceans and procedural oceans. On 1.21.11, ocean textures cover the full surface continuously and keep the same scale when subdivisions change.
- **Particle Plus**: enhanced particles — morph, collision appearance and tinting, favorites browser, additional render textures, Additive materials
- **PBR texture tiering**: per-bone/per-group PBR overrides (smoothness, metalness, porosity, emission, normal intensity)
- **Bone textures**: independent texture assignment per bone
- **Premiere export**: exports movies as Premiere Pro XML projects alongside SRT subtitle files
- **Three clip types**: hotbar clips, movie clips, and replay clips
- **Action overlay**: each model form can configure overlay action layers (`actions_overlay`) blended with base actions during playback
- **Action timeline endpoints**: after picking an action and an animation on the actions track, paired endpoint keyframes are inserted at the end of the animation, forming trimmable, loopable and overlayable action segments; controlled by the "Create animation track start keyframe" setting
- **Additive animation**: overlay animation support with multi-layer blending
- **Molang variable sharing**: interop toggle for variable action models; when on, Molang variables are shared across actions
- **Animation state editor**: animation state editing with enhanced layout and pose insertion
- **Mini windows**: dockable mini-window system (movie panel, dashboard, etc.) with drag and layout memory
- **Replay time control**: replay clips support speed adjustment, reverse playback, and propagation range
- **Clip visibility**: temporarily hide specific clips
- **Keyframe editor enhancements**: split view, embedded inspector, action timeline evaluation, PBR keyframe factory
- **CML settings panel**: independent settings module with General, Appearance, Editor, Display, Fluid Simulation, Model Block, Pose Track Selection, Replay Editor, and other categories

### Limb Selection

- Left-click a visible limb in the form editor's model preview to select its bone. In 1.21.11, this also works with Iris shaders or model outlines enabled.
- Hold `E` (remappable under the "Transformations" keybind category) to enter limb selection and release to leave. It only works inside BBS screens and yields while typing in a text field.
- **Left / right click**: left click selects the actual limb you clicked (ignoring bone picking overrides), right click selects through the overrides. The override mapping happens when the pick result is read, so a stale stencil buffer can never cause the wrong bone to be picked.
- **Inserting keyframes**: while the animation state editor or the film replays panel is open, both buttons insert a keyframe for the target bone while the key is held — left click for the actual limb, right click for the bone the overrides point to.
- **Focused picking**: while held, the gizmo, axes, camera reference guide and IK debug overlay are hidden and the hitbox is not drawn; the model switches to the vanilla entity shader and the selected actor is drawn in front of the other models. The preview grid and UI panels stay as they are.
- **Performance and help**: switching shaders keeps the GPU VAO render path, so scenes with many actors no longer drop frames; hover "Limb selection" in the keybinds page for the step-by-step guide.

### Vanilla Enhancements

| Feature                            | Description                                                                                                                                       |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| Animation-to-pose search box       | Adds an animation search box to the animation-to-pose window                                                                                     |
| Sound selector tree list           | Sound selector shown as a tree for easier browsing                                                                                               |
| Double-click clip to edit          | Double-clicking a clip on the timeline opens its editor; supports both BBS built-in clips and addon-provided clips such as Lezy                     |
| Glowing chroma block (NYK)        | Adds a glowing chroma block                                                                                                                      |
| IRLights plugin localization       | Localization of the IRLights plugin                                                                                                              |
| POV plugin track localization      | POV editor HUD, hand and action track names plus the "Hotbar / Hand / BodyPart / POV Actions" tooltips display in Chinese under a Chinese game language |
| Lezy illusion track localization   | bbs-lezy's illusion / illusion_transform tracks display as "幻影 / 幻影变换"                                                                       |
| Improved texture manager           | Adds grid mode and thumbnails                                                                                                                     |
| vfx plugin localization & enhancements | Localization and enhancements for the vfx plugin                                                                                             |
| Replay category operations         | Multi-select drag and category renaming                                                                                                           |
| Replay editor track order unlock   | The track list gains a lock button above it: unlock to drag track rows into a new order (within the same level and group, parent rows carry their subtree); the order is saved automatically; right-click the button to restore the default order |
| Preview toolbar tool overflow      | A hamburger overflow button is fixed at the right end of the toolbar below the preview window: hovering expands the stowed tools upward (with a slide animation), left-click pins/unpins (pinned shows a selection marker), right-click chooses which tools to stow (one-click restore all); stowed tools are hidden from the bar and their mirror buttons behave exactly like the originals; the state is saved automatically |
| Movie library interface rework     | The library column view now matches the BBSFS native card style: card-like columns (drop shadow, raised panel and divider outline, accent bar on the active column), sunken top/bottom bars, unified row hover/selection/drop styling, horizontal scrollbar and drag-follow card colors, and a dark fade at the bottom of lists |
| Movie library remove menu          | Right-click "Remove folder" now opens a submenu: "Remove from library" only hides the folder from the library view (files untouched); empty folders additionally offer "Remove this folder" for physical deletion (with confirmation); after either removal the columns expanded into that folder collapse automatically |
| Undo history panel improvement     | More readable operation summaries; wider history popup                                                                                            |
| Shader curve selection UI          | Improved interaction and layout of the shader curve picker                                                                                        |
| Disable Ctrl+B screen reader       | Blocks the vanilla Ctrl+B screen-recap shortcut                                                                                                   |
| Complete vanilla image disguise    | Adds UV offset support                                                                                                                            |
| Shader curve track name optimization | Merged from the tools plugin                                                                                                                    |
| Sun/moon declination & focus keyframes | Merged from the tools plugin                                                                                                                 |
| ItemStack track improvements       | Adds transform support                                                                                                                            |
| Auto-save presets                  | Available in the IK, physics chain, bone constraint, and pose preset menus. Consecutive changes are saved together in the background after editing pauses. |
| Configurable custom hotkeys        | Custom hotkeys such as Shift+W (select all keyframes at the current time) are integrated into BBS UI keybindings under the "Keyframe Editor" category and can be remapped |
| Limb selection                     | Hold E (remappable under the "Transformations" keybind category) to enter limb selection: left click picks the actual limb, right click picks through the bone overrides, and both buttons insert keyframes while a keyframe editor is open; the gizmo and debug overlays are hidden while held — see "Limb Selection" above |
| Actions page list height           | The Actions and Animations lists in the model editor's actions page can be resized by dragging their bottom edge; double-click to reset and the height is stored in the layout config |
| Right-click reset on every setting | Every setting in this mod's settings screen offers the vanilla right-click "Reset value", including settings that still hold their default value and therefore get no menu entry from vanilla; custom rows such as the four transform steps and the Blockbench path are covered too, and the screen refreshes right after a reset |

### Model Presets

- Select an entry in the bone list's preset menu and enable Auto-save. The toggle is white when enabled and gray when disabled. The icon at the right of the preset shows its status. Green means enabled, yellow means queued or saving, and red means the save failed. Hover over the icon for details.
- Each model block keeps its own auto-save setting, target, and pending changes. When a form switches models, queued saves use the data captured before the switch. Models with the same preset group share a library. Explicitly binding two blocks to the same preset writes to the same entry.
- Open Preset Folder sits to the left of Remove in the IK, physics chain, bone constraint, pose, shape key, and Morph mapping preset menus. Adding, editing, or deleting IK, physics chain, bone constraint, or pose preset files outside the game refreshes the menu. Reapply a preset to load its updated settings into a form.

### Model Pack Import and Export

Both the native BBS and Cubed model lists support ZIP model packs.

- **Export.** Select two or more model forms, right-click one of them, and choose **Export Model Pack**. The ZIP contains the complete model folders, including nested models, textures, animations, and presets. Selected forms from user categories retain their settings and order within those categories. Provide any resources referenced outside the model folders separately.
- **Import.** Drop a single model pack ZIP onto the model list, or right-click an empty area and choose **Import Model Pack** to select a file. Installation starts when you confirm. Expand the folders in the preview to inspect files and category members. Both **Models** and **Categories** use the same checkbox icon to select or clear all eligible models. Click an eligible model within a category to toggle its selection while keeping the current expansion and scroll position. The preview marks file conflicts and preserves existing files.
- **Import categories only.** If BBS already recognizes a local model with the same key as a model in the pack, select a user category that contains it. The new category references the local model and leaves its files intact.
- **Built-in models.** Model packs can share forms that reference built-in models from BBS or other mods. The preview shows each provider’s mod ID, and import reuses the installed built-in model. If the required mod or model is missing, the affected forms are skipped and other eligible items can still be installed.
- **Category names.** Import keeps the names stored in the pack and adds a number when a name is already taken.

### Particle Pack Import and Export

In the BBS particle list, hold `Ctrl` and click to add or remove presets from the selection, or hold `Shift` and click to select a range in the current list. Valid selections carry across folders and searches. These controls also work in the BBS 2.8 grid view.

- **Export.** Right-click a preset and click the upload icon in the menu toolbar. Right-clicking within the selection exports the entire group. Right-clicking elsewhere on a preset exports that preset. The preview lists presets, bundled textures, and external dependencies. The ZIP keeps each preset and bundled texture at its original relative path.
- **Import.** Right-click an empty area of the list, click the download icon, and choose a ZIP. Select presets individually or use the checkbox icon to select or clear them all. The import button shows the number of selected particle presets and bundled textures, counting each shared texture once. Confirm to reuse identical files, skip presets with conflicting files, and refresh the list.

### Vanilla Fixes

| Feature                          | Description                                                                                                                                       |
| -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| Input-method conflict fix        | Compatibility with IMBlocker; fixes inability to switch Chinese input inside BBS UIs                                                              |
| Curve crash fix                  | Fixes a crash in BBS 2.2 curve clips when flight mode is enabled                                                                                   |
| Flight mode curve fix (NYK)      | Curve keyframe edits remain effective after flight mode is enabled                                                                                |
| Timeline ruler occlusion fix     | Fixes keyframes/clips still being clickable when covered by the timeline ruler                                                                    |
| Clip drag fix                    | Fixes clip segments snapping back or sticking in BBSFS                                                                                            |
| Playhead offset fix              | Fixes the projectile trajectory veering left                                                                                                     |
| Model texture error fix          | Fixes BBS picking `_S`-suffixed textures as the default model texture when the texture name does not match the model name                          |
| Color inflation fix               | Fixes model color inflation                                                                                                                       |
| Shader curve fix                 | Merged from the tools plugin, with its issues resolved                                                                                             |
| Disable BBS F10 blackboard      | Blocks the BBS built-in F10 blackboard shortcut                                                                                                   |
| Mute issue fix                   | Fixes BBS muting when the audio output device is switched                                                                                        |
| Keyframe color-bar break fix     | Fixes color bars breaking apart for identical parameters                                                                                          |
| Blockbench step animation fix    | Fixes Blockbench-exported Bedrock animations treating step keyframes as linear interpolation                                                     |
| Bedrock scalar channel fix        | Fixes Bedrock's bare-number shorthand (e.g. `"scale": 2`) being silently dropped by BBS, making bone scale animations ineffective; now normalized to `[2,2,2]` |
| X-Ray particle viewport fix      | Fixes the editor preview viewport (model block page, movie page, etc.) turning black or covered by the block atlas when the scene contains an AAA particle with X-Ray rendering enabled |

## Code Organization

The enhancements use Mixin to reach upstream private members. To keep this maintainable, each access has exactly one definition:

- **One Accessor per target**: the interfaces under `gbeic.bbsplusplus.mixin.client.accessor` are the single implementation and are the ones registered in the mixin config. `gbeic.bbsplusplus.api` no longer keeps a second, functionally identical declaration, and callers reference the mixin-side interface
- **One Mixin for equivalent injections**: when several mixins share the same target method and injection point they are merged into a single multi-target `@Mixin`, such as the reset-to-absolute reset shared by the model root transform, limb and anchor tracks, instead of duplicating the implementation per track
- **Version adapters**: when the two sides differ only by a few renamed APIs or moved packages, the shared source calls a small version-side adapter (camera matrices, render-event registration, the icon matrix, GameMode access) instead of branching on the version inside the shared layer
- **Separate build targets**. Shared code lives in `src/main/java`. Gradle selects `src/main/java-1.20.x` or `src/main/java-1.21.11` by Minecraft version, selects `src/main/java-bbs27` or `src/main/java-bbs28` by BBS version, and filters the Mixin registrations accordingly.
- **Release resources.** Mod Menu and the BBS Plugins Menu use the 256 × 256 Cubed icon bundled in the JAR. The repository retains the 720 × 720 source icon. Item Spray, AAA Particle, and Additive icons use lossless compression. The English and Simplified Chinese translation tables use compact UTF-8 JSON.
- **Compatibility check**: `scripts/check-class-diff.ps1` compares the 1.20.1 and 1.21.11 artifacts and records, in an allowlist, every class that exists in only one of them. Only an unregistered missing class counts as a regression

## Support and Credits

With a BBS Plugins Menu build that supports multiple sponsor images, open **Plugins Menu → Sponsor → BBS Cubed**. The page follows the BBS language setting and shows labeled WeChat reward codes for Gbeic and 一阵泠风 at the bottom.

- **一阵泠风** currently maintains BBS Cubed. You can support its development on [Afdian](https://ifdian.net/a/yizhenlingfeng) or visit the maintainer’s [Bilibili profile](https://space.bilibili.com/390429254).
- Thanks to **Gbeic** and **Snowstar** for their contributions to the project. You can visit [Snowstar’s Bilibili profile](https://space.bilibili.com/472893120).

### WeChat Rewards

Scan the author’s reward code with WeChat. Select an image to view it at full size.

| Gbeic · Previous author | 一阵泠风 · Current maintainer |
| :---: | :---: |
| <a href="src/main/resources/assets/bbsplusplus/gbeic-wechat-reward.png"><img src="src/main/resources/assets/bbsplusplus/gbeic-wechat-reward.png" alt="Gbeic’s WeChat reward code" width="240"></a> | <a href="src/main/resources/assets/bbsplusplus/yizhenlingfeng-wechat-reward.png"><img src="src/main/resources/assets/bbsplusplus/yizhenlingfeng-wechat-reward.png" alt="WeChat reward code for 一阵泠风" width="240"></a> |

## Open Source License

- This project is licensed under **GNU LGPL-3.0-or-later**; see [LICENSE](LICENSE) for the full text
- You may freely use, study, modify, and distribute this project; derivative works must remain under LGPL-3.0 or later
- Copyright (C) 一阵泠风, Gbeic, snowstar
- This project is an extension plugin for [BBSFS](https://github.com/Wemppy4/bbs-fs), implemented via Mixin

### Mod Changelog

#### 3.7 (Model presets and background auto-save)

- Reduced the size of release JARs with a 256 × 256 mod icon, lossless compression for the Item Spray, AAA Particle, and Additive icons, and compact translation tables. The Minecraft 1.21.11 JAR omits the empty IRLite and VFX Mixin configurations and their dedicated plugin classes.
- Added [film pack export](#film-selection-and-statistics-preview) to the native BBS and Cubed film libraries. Select films across folders, name the pack, and export the films with their local assets. A world snapshot and separate model and particle packs are selected by default when available. The resource preview shows plugin IDs and lists the models used from each plugin on hover. The Minecraft row shows the game version and has no tooltip.
- Film packs now bundle local media referenced by image and video clips and replay forms, along with BBS and save-local structure files. Import restores the assets at their original paths.
- Fixed model pack export from imported worlds when a model is available only in BBS’s global assets folder.
- Fixed film pack exports interrupted by Voxy cache updates during world shutdown. World snapshots skip the `voxy/` directory at the root of the save.
- Added [asset import from the title screen](#asset-import-from-the-title-screen). The shared entry uses the native BBS icon, and Asset Import uses the BBS download icon. The standalone import button sits above the language button. The ZIP list shows gray type labels and native row stripes for film, model, and particle packs. Preview individual packs or import the full queue. Select films individually or use the select-all control before installing them in a local save or a separate save created from a compatible snapshot. Films already present at the same path are skipped and counted in the results.
- Added [ZIP model pack import and export](#model-pack-import-and-export) to the native BBS and Cubed model lists. Export model folders and user categories together. Drop a model pack ZIP onto either list to preview it, then confirm to install the selected contents. Select or clear all eligible models from either tab. Clicking a model within a category toggles its selection in place. If a model with the same key already exists locally, you can import its category on its own. Model packs also share built-in model forms and show their required mod IDs. Imported categories keep their names.
- Added [particle pack import and export](#particle-pack-import-and-export). Select multiple presets, preview the archive, and choose which presets to import. The preview supports selecting or clearing all presets, and the import button shows counts for selected presets and distinct bundled textures. ZIPs keep the relative paths of presets and bundled textures. Import reuses identical files and skips conflicting presets.
- Auto-save batches consecutive changes and reads, compares, and writes presets in the background to reduce interruptions while editing.
- Each model block and model has its own auto-save binding. Switching models keeps pending changes with their original preset.
- Preset rows now show their auto-save status on the right, and preset menus include an Open Preset Folder button.
- Fixed stale preset menus after a preset file changes outside the game.
- Added a BBS 2.8 build for Minecraft 1.20.1 that retains existing clip, form, and effect IDs. Adapted Rig preset auto-save, keyframe properties, and the hotbar track, including migration of legacy main-hand and hotbar item transforms.
- Updated film library and particle folder navigation for BBS 2.8 and adapted UV transforms, texture grading, and Morph to the new model renderer. World films still honor the shader curves toggle.
- Connected Premiere export to the BBS 2.8 recording completion callback and kept the XML, SRT, and separate audio export settings.
- Added an IntelliJ IDEA configuration for the BBS 2.8 client. A separate Gradle project cache prevents missing-class crashes when entering a single-player world after switching BBS builds.
- Added a BBS Plugins Menu sponsorship page in English and Simplified Chinese with the current maintainer’s Afdian and Bilibili links and credits for previous authors. The mod bundles labeled WeChat reward codes for Gbeic and 一阵泠风, shown as two columns at the bottom of the sponsor page. The repository retains the compressed 720 × 720 source icon, about 49% smaller than the original.

#### 3.6.9 (Fix the injection conflict with BBS-POV + configurable transform steps + animation baking performance)
* **Resampled-action guard works again**: BBS-POV 1.0.1 redirects the `ActionClip.applyClient` call in `Replay#applyClientActions`, and a call site allows only one `@Redirect`, so the injection this mod had placed there was skipped silently and the guard against irreversible actions during resampled replay time stopped applying — no error, no crash. The guard now injects into `ActionClip#applyClient` itself so both mods take effect, and `require` is raised from `0` to `1` so a signature change fails at startup
* **Configurable transform steps**: "Pose & Animation" gains translate, scale, euler rotation and pivot step options (defaults 0.062 / 0.25 / 15 / 0.062), matching the amount vanilla changes per arrow click or Ctrl+drag, and edits apply immediately. Only the step changes — the quaternion rotation row and plain dragging keep vanilla sensitivity
* **Right-click reset on every setting**: every setting in this mod's screen offers the vanilla "Reset value", including settings still at their default (which vanilla therefore gives no entry) and custom rows, with the screen refreshing right after a reset
* **Animation baking no longer freezes the editor**: only the selected animation state is sampled on a dedicated daemon thread with independent model, animation and Molang snapshots. Its row shows live progress, switching states cancels other unfinished jobs, and completed keys are submitted on the render thread as a single undo entry. There is no pose-key limit; empty animations are ignored
* **Empty action overlays no longer make YSM animations stutter**: with `snow_actions` enabled, BBS expanded an empty overlay into the default `idle` action and applied it alongside the current YSM action every frame. Overlay animators are now created only for configurations that explicitly contain actions, leaving native YSM playback untouched while preserving configured timelines and overlays
* **Lower baking and preview costs**: pose keyframes retain only the bones used by the animation instead of the whole model. Model previews reuse glint scan results within each render frame, avoiding repeated bone traversal and temporary object creation
* **Particle Plus ported to 1.21.11**: particle morph, collision appearance and tinting, the Additive material and the editor UI behave exactly as on 1.20.1, and the 1.21.11 mixin self-check grows from 18 entries to 21. The Additive material needs a pipeline of its own, since upstream ships only the opaque and blend particle pipelines and 1.21.11 offers no way to switch blend state on the fly; if it cannot be created, rendering falls back to the regular particle layer. The solid red rectangle in the preview is fixed: the gizmo axes treated the inverse of `camera.view`, which holds rotation only, as a full camera matrix and lost the `camera.position` translation. `sun.misc.Unsafe` is no longer referenced statically (the package is not visible under Java 21) and is obtained by reflection instead. Sources are split by version, and the 1.21.11 file controls only offer save-as, leaving undo to the upstream panel
* **Code organisation**: five duplicated `@Accessor` declarations are merged (film controllers, clips, clip panel, dock layout, film panel layout). Each target now keeps only the interface under `mixin.client.accessor`, and all callers point at it; the second, functionally identical declaration in the `api` package is removed. Injected method names are unchanged, so existing behaviour and saved data are unaffected. The reset-to-absolute reset shared by the model root transform, limb and anchor tracks is merged into one multi-target mixin, which also fixes multi-selection resets only zeroing the primary keyframe. Two identical formatter methods in `/bbsplusplus debug` are merged into one with unchanged output. Empty overrides and private members were reviewed item by item and all have a purpose (interface abstract methods, `@Shadow` declarations, deliberate no-ops that block vanilla behaviour, mixin injection handlers), so none were deleted; the files touched in this pass also had inline fully-qualified names and outdated comments cleaned up. `scripts/check-class-diff.ps1` now records expected differences in an allowlist instead of comparing a missing-class count, so only an unregistered missing class fails the check
* **Multi-version de-duplication**: implementations that were identical on 1.20.1 and 1.21.11 now live in the shared source set, and the version directories keep only the API differences. Five groups were merged — item spray simulation and global rendering, the category home layout, particle morph and collision appearance, and the automatic spectator-mode restore state — removing one duplicate copy on each side, while camera matrices, render-event registration, the icon matrix and `GameMode` access stay behind as small version-side adapters. The remaining 24 version file groups were classified item by item as shareable (8), partially shareable (10) and must-stay-separate (6); the result is recorded without forcing a merge of implementations whose render pipelines differ
* **Fixed random fluid disguise jitter**: selecting this mod's fluid form in a player disguise or a film replay made the water surface jitter violently for a while and then settle, and editing again brought it back. The injected force had no per-step ceiling while the diffusion/dissipation step only advanced on render frames throttled by wall-clock time, so during replay or editing the injected energy outran dissipation and the amplitude grew without bound until a rebuild reset it. The simulation now advances at a fixed step from the client tick with a per-cell amplitude clamp, decoupling force injection from frame rate; the fluid's physics interaction and appearance settings are unchanged
* **Build and initialization**: `build12111` runs the shared tests. The Model Morph tests run on 1.20.x. Optional registrations check their dependencies, and the 1.21.11 Mixin self-check reads the packaged configuration.
* **Fixed model picking on 1.21.11.** A normal left-click selects visible bones in the form editor, respecting texture transparency. Pick readback now restores the pixel transfer state to prevent buffer-size errors.
* **Fixed item spray on 1.21.11.** Realtime spray continues from the emitter's world position in the intended direction after the model block editor closes. Deterministic spray remains reproducible at the same seed and simulation time.
* **Fixed fluid previews on 1.21.11.** Full and procedural oceans use continuous texture coordinates to remove stripes from per-cell tiling. Preview lighting follows the model transform, and the picking pass skips the extra fluid colour draw.
* **Fixed Iris texture cleanup on 1.21.11**: PBR texture cleanup now tolerates cache changes triggered during client shutdown or resource reloads.
* **Fixed spectator-mode recovery for saves with the same name**: new single-player recovery records match the save folder, so opening another save with the same display name leaves the record intact. Existing records can still be read.

#### 3.6.8 (Remove vanilla glow, outline performance cleanup)
* **Vanilla Glow removed**: the toggle, its additive layer and the related API are gone. Outlines now consist only of the solid / gradient shell and LabPBR emission. Legacy `outline_vanilla_glow` / `overlay_vanilla_glow` keys are ignored and do not affect the outline itself
* **No more per-frame rebuilds on static models**: pose values are quantised to 1/4096 in the shell cache key, so sub-pixel jitter from IK, physics or constraint settling no longer invalidates the whole shell
* **Gradient cost**: the screen-space frame is updated only when an active gradient layer exists, so solid outlines skip the matrix inversion entirely
* **Safer cache fallback**: a failed shell build is logged once and falls back to immediate rendering; the depth pass pairs entries by model and config instead of clearing the whole frame queue on one mismatch
* **Limb selection**: the former "ignore picking override" hotkey became a held limb selection mode (E by default, remappable under the "Transformations" keybind category). Left click selects the actual limb, right click selects through the bone overrides; while held the gizmo, axes, camera reference guide and IK debug overlay are hidden, the model switches to the vanilla entity shader and is drawn in front of the other models. Releasing restores everything, and it only applies inside BBS screens
* **Limb selection pick keyframes**: while the animation state editor or the film replays panel is open, both buttons insert a keyframe for the target bone — left click for the actual limb, right click for the bone the overrides point to
* **Limb selection picking**: the stencil buffer always records the actual limb, and bone overrides are applied when the pick result is read, so a stale buffer can never select the wrong bone; the form editor never picked on right click before, so the preview renderer now handles it
* **Limb selection performance**: switching to the vanilla shader keeps the VAO render path instead of falling back to per-vertex CPU transforms, fixing the frame drop while the key is held
* **Limb selection tutorial**: hovering "Limb selection" in the keybinds page shows a step-by-step usage guide in both Chinese and English
* **Actions page list height**: the Actions and Animations lists in the actions page gain a 6px drag band on their bottom edge (straddling the border so it does not steal clicks from the row below); drag to resize, double-click to reset, and the height is stored in the layout config

#### 3.6.7 (Outline gradients and apply to child bones)
* **Gradient outlines**: the colour row gains a mode icon that switches between solid and gradient. Turning it on seeds both stops with the current colour, so nothing jumps; the swatch slot becomes a direction button for vertical / horizontal ramps, and a gradient strip expands below the row
* **Gradient strip**: the swatch edits the selected stop, dragging moves it, and right-clicking adds or removes stops (at least one remains). Stops are stored in bone pose data and written to keyframes
* **Projection**: main-colour gradients project along the screen (vertical on the screen's up axis, horizontal on its right axis, normalised over the model's bounding-box extent), so the rim never turns into a solid band from any angle and the shell is rebaked when the camera turns; per-face gradients use each face's own axes — X / Y on front, back, left and right, X / Z on top and bottom — so a ramp keeps its orientation when the model turns
* **Precedence**: face gradient > face colour > main gradient > main colour
* **Apply to child bones**: the new icon on the pose editor's colour row (shown in gradient mode) copies the current gradient to all child bones and clears their leftover gradients
* **Overlay and per-face**: the overlay layer supports gradients too, "Follow Main Colour" clears the six face gradients, and auto-expansion accounts for gradient settings
* **Save compatibility**: old projects without gradient keys load as solid
* **Multi-version**: on 1.20.1 / 1.20.4, LabPBR emission samples a 64×1 gradient strip per pixel; 1.21.11 gets gradients through vertex colours (the screen-space projection applies to 1.20.x only — the 1.21.11 port still samples in model space)
* **Apply All to Children**: a full-width text button above "Outline" copies both layers of the current bone's outline (colors, gradients, widths, emission, vanilla glow, face culling, per-face colors and gradients) onto every child bone in one click, so nothing has to be right-clicked item by item
* **Colour row layout**: solid mode hides the "apply to child bones" icon (the swatch's right-click covers it); in gradient mode the direction button is pinned to the swatch's left edge so the three icons sit next to each other, and the gradient strip gains a wider gap to the stop swatch
* **Trimmed context menu**: "Follow Main Colour" keeps only the "apply to child bones" entry on its right-click menu; the redundant "Reset this bone" entry is gone
* **Solid outlines no longer bleach under shader packs**: the 1x1 emissive texture generated for solid colours was written as a single-channel (grayscale) PNG, which discarded both hue and emission strength; with Iris enabled the emissive pass washed the rim to near white, and colour only came back with "Vanilla Glow" switched on. Writing it as RGBA keeps the picked colour and the emission strength

#### 3.6.6 (Outline overlay and per-face colors, 1.21.11 rendering, Bedrock step keyframe fix)
* **Emission now drives LabPBR**: the old "glow" value was effectively a switch, since every value from `1` to `255` painted the same result. It now writes the alpha of the LabPBR emissive channel directly: `0` emits nothing and `1`–`254` ramp linearly, with `255` left unused because the standard reserves it for "no emission". The channel is only read by a shader pack that declares the `normals` / `specular` samplers, so without shaders the outline stays a solid shell
* **Vanilla Glow split out into a toggle**: the older "uniformly brighter rim" effect is now a separate "Vanilla Glow" switch below "Emission". It needs no shader pack and clashes with most of them
* **Layered outline rendering**: the solid shell always contains every outlined bone, and emission and vanilla glow became additive layers on top of it. The two never affect each other and neither changes the silhouette or the base color; the shell cache was collapsed into a single buffer to match
* **Face culling toggle**: a per-bone "Face Culling" option, on by default. Turning it off draws the shell double-sided so flat planes and decals keep their outline from every angle, at the cost of twice the vertices
* **Collapsed cubes no longer produce outlines**: the zero-thickness planes and lines Blockbench routinely writes regained area once the shell was inflated, leaving a thin sliver on screen. Flat axes are now detected from the real bounding box, so only faces that actually have area are drawn
* **Legacy save compatibility**: bones whose old "glow" was on get "Vanilla Glow" enabled on load, so the upgrade keeps the previous look; bones that had it off do not gain a glow
* **Step keyframe detection**: previously any keyframe carrying `pre` was treated as a step, but Blockbench writes `pre` and `post` on every keyframe that has a previous value (both identical on smooth keys), so smooth animations were played back as steps. Detection now follows the interpolation declared in the file: a keyframe is a step only when its `pre` differs from its `post`, or when the previous keyframe declares `easing: "step"`
* **Step interpolation**: step keyframes use BBS's built-in step interpolation (`CONST`), so cubic model animation holds the previous value and snaps on that key as intended
* **Segment after a step keyframe**: converting an animation to pose keyframes used to copy the step key's interpolation onto the pose key as well, holding the segment leaving that key. It now takes the interpolation of the next keyframe, so the segment after a step is smooth again
* **Pose baking**: keeps step keyframes in the same way, without holding an extra segment
* These changes only affect animations containing step keyframes; pure catmullrom or linear animations play as before
* **Outline overlay**: a new "Outline Overlay" toggle wraps a second outline around the current one and opens an equal "Overlay Outline" section below it. Both layers keep independent color, width, emission, vanilla glow, face culling and per-face colors; every value is stored in bone pose data and interpolated by keyframes. The overlay width means "how much further out to extend", and shells are drawn widest first so the inner ring covers the wider one to form a double ring
* **Per-face colors**: each layer gains a collapsible "Advanced" subsection where the front / right / back / left / top / bottom faces can be colored individually. Faces that were never set follow the layer color, and "Follow Main Colour" restores all six at once. Face colors snap to the nearest keyframe instead of interpolating
* **1.21.11 rendering**: UV transform, texture tint / whiten and Enchant Glint now actually render on 1.21.11 — the UV transform is applied while vertices are written on the CPU, and tint / whiten and glint each take over the model submission instead of only changing the UI
* **1.21.11 picking**: fixed bones not being selectable in the panel and the model editor preview, clicks landing on gizmo handles, and an uncleared depth buffer making whole frames miss
* **Undo keeps the track list scroll**: undo only reverts data now, so it no longer scrolls the replay list back to the top or pushes the keyframe editor's track list back to the very top
* **Build output separation**: the 1.21.11-only mixin config and shaders are no longer packaged into the 1.20.1 / 1.20.4 jar, so older versions no longer crash at startup on missing classes

#### 3.6.5 (Per-bone model outlines + pose panel cleanup)
* **Per-bone outlines**: outline settings moved from the model `config.json` into bone pose data, alongside PBR and Enchant Glint. Each bone can enable its own outline and set color, width, glow and non-outlined block size; values support keyframe interpolation. Legacy outline keys in `config.json` are no longer read, so existing projects need to re-enable outlines in the pose editor
* **Pose editor layout**: a collapsible Outline section is added below PBR, and Enchant Glint becomes its own section below Outline. Right-click applies outline and glint settings to child bones
* **Enchant Glint rework**: the section now supports color, alpha, flow speed and brightness; values are stored in bone pose data and support keyframe interpolation
* **Iris compatibility**: on 1.20.1 / 1.20.4, when a shader pack takes over world rendering the glint is drawn as a second pass of the same group VAO with the vanilla glint program; the built-in shader and the pack path share the same phase, so flow speed matches with shaders on or off. Packs without `gbuffers_armor_glint` fall back to `gbuffers_textured`
* **Settings cleanup**: removed the Enchant Glint category and toggle from the BBS++ settings page; the pose editor section is always shown, and the glint data/render path is unchanged
* **Film track inspector**: in the film editor, the keyframe inspector for limb tracks now adds collapsible PBR, Outline and Enchant Glint sections below the material section for per-bone adjustments; the same sections in the pose track keyframe inspector apply to the selected bone
* **Outline rendering**: shell geometry is built and cached per bone; models without outlines skip shell building and depth prepass
* **Outline toggle sync**: after reopening the pose editor, the Outline, Enchant Glint and PBR controls now refresh with the auto-selected bone, and the UV transform section's default expanded state updates too; a rendered outline no longer appears disabled
* **Enchant Glint color fix**: with shaders enabled, the in-world glint color now matches the editor color; the default white no longer renders purple
* **UV transform section**: the model form editor gains a collapsible UV transform section for texture offset and scale; the UV values apply to both the model shader and the built-in Enchant Glint shader. UV is a form-level property, independent of individual bones and their keyframes, so the film pose and limb track inspectors do not expose this section
* **Texture button layout**: "Pick texture…" and "Bone texture" now share one row at the top of the model form editor; the bone texture button no longer takes up space at the bottom of the pose panel
* **Multi-version support**: 1.20.1 / 1.20.4 and 1.21.11

#### 3.6.3 hotfix (Replay list position kept on undo + action timeline endpoint fixes)
* Fixed the replay list being forced back to the top when undoing in the film editor's replay track editing; undo now only reverts the data without moving the list
* Fixed the end endpoint not being rebuilt after choosing an animation in the animation list of the actions track (`snow_actions`); the endpoint length now follows the selected animation's actual duration
* Fixed a 1-tick "fake endpoint" being inserted when an action has no animation of the same name on the model; no endpoint is inserted now and it is generated once an animation is selected
* Fixed the paired endpoint keyframe not syncing loop, speed, fade and start tick when they are changed on either end of the segment
* Renamed the snow_actions setting to "Create animation track start keyframe" and rewrote its description to state the actual behaviour: picking an action and an animation creates a start keyframe and its paired end keyframe

#### 3.6.3 (Blockbench step keyframes + timeline viewport kept on undo)
* Fixed step keyframes of Bedrock animations exported from Blockbench being played as a linear slide in block model animations; pose tracks baked by the "auto-load animation file" option keep the step as well
* Fixed the timeline being forced back to its pre-edit position after undoing a clip or keyframe change in the film editor; the camera / action and replay / keyframe timelines now keep the pan, zoom and track scroll position you had before undoing

#### 3.6.2 (Fix for black editor preview with X-Ray particles)
* **Symptom**: when the scene contains an AAA particle with X-Ray (ignore depth) enabled, opening the model block page, the movie page or any other editor preview leaves the 3D viewport completely black (only the sidebar UI and the gizmo remain visible), or reverses into the whole viewport being covered by the block atlas — without any error in the log
* **Root cause**: X-Ray rendering draws the particles a second time outside the main render pass. Effekseer's native layer bypasses Minecraft's `RenderSystem` and calls `glActiveTexture` / `glBindTexture` directly, so the `RenderSystem` texture cache drifts away from the real GL state. Later draws believe the texture is already bound and skip rebinding, sampling an empty texture or the block atlas, which turns the whole viewport black or floods it with atlas content
* **State restoration**: the X-Ray pass is now wrapped in `try/finally`, so depth range, depth function, depth writes, depth test, framebuffer binding and viewport are unconditionally restored to their entry values, even if drawing throws midway
* **Texture cache resync**: on exit, texture units 0~7 are rebound through `RenderSystem` using the real GL binding (the binding itself is unchanged, only the cache is corrected). This clears whatever state Effekseer left behind without the previous side effects of an all-black viewport (clearing bindings) or an atlas-flooded viewport (rolling back bindings)
* **Compatibility**: the fix lives in the separate X-Ray drawing pass and does not affect particle visibility, the X-Ray effect itself, or translucency ordering

#### 3.6.1 (Movie editor timeline lock + track name localization + AAA Particles 2.3.4)
* **Timeline lock**: right-click the editor icons in the top bar to lock or unlock a timeline; locked icons are dimmed, the `·` editor-cycle hotkey only visits unlocked modes, while locked modes remain selectable by icon
* **Per-movie state**: lock state is saved with the movie and restored after switching movies or restarting; at least one mode always stays unlocked
* **POV editor mini-window**: the POV editor now supports the same right-click "Convert to mini window / Restore" flow as camera and replay
* **POV track localization**: POV editor HUD, hand and action track names plus the "Hotbar / Hand / BodyPart / POV Actions" tooltips now display in Chinese under a Chinese game language
* **Lezy illusion track localization**: bbs-lezy's illusion / illusion_transform tracks now display as "幻影 / 幻影变换"

#### 3.6.0 (Horizontal folder columns + shortcuts + track order unlock + tool overflow)
* **Preview toolbar tool overflow**: a hamburger "tool overflow" button is fixed at the right end of the toolbar below the preview window. Hovering expands the stowed tools upward (with a slide animation that retracts when the mouse leaves); left-click pins/unpins, and a pinned button shows a selection marker; right-click opens a checklist of which tools to stow, with one-click restore of all. Stowed tools are hidden from the bar, which re-centers automatically; the mirror buttons in the expanded bar match the originals exactly in icons (including dynamic ones like play/pause), left-click actions, and right-click menus. With "auto-hide" enabled, hovering the expanded bar also counts as the toolbar; the stow state is saved automatically and restored when the film editor reopens
* **Replay editor track order unlock**: the track list's bottom-left button column (above "Expand/collapse all groups") gains a lock button whose icon shows the lock state in real time. Once unlocked, track rows can be dragged in the name column to reorder — an insertion indicator is shown while dragging and the order is saved on release, surviving category/replay switches and game restarts. Rows are limited to moving within the same level and group, and dragging a parent row carries the whole subtree; right-clicking the button offers "Restore default order"; normal clicks on track rows (insert keyframe, fold toggle) are unaffected
* **Removed the right movie list**: movies and subfolders now live entirely inside their columns
* **Expand to the right**: clicking a folder adds a child column, recursively; when columns exceed the available width they all shrink proportionally, with horizontal scrolling only after the minimum width
* **Shortcuts**: a leftmost shortcut column pins folders via right-click for quick access
* **Movie library interface rework**: the column view now matches the BBSFS native card style — card-like columns (drop shadow, raised panel and divider outline, accent bar on the active column), sunken top/bottom bars, unified row hover/selection/drop styling, horizontal scrollbar and drag-follow card colors, and a dark fade at the bottom of lists
* **Animations**: column width scaling and horizontal scrolling use smooth transitions with BBSFS-native colors and row heights
* **1.21.11 support**: all of the above is available on Minecraft 1.21.11

#### 3.5.9 (New movie library rework)
* **Movie library home**: When "New movie library interface" is enabled, the movie panel's Landing home is replaced by a library workspace with All Films and the folder tree on the left and the movie list on the right. Search, sorting, and the default location share state with the original movie list overlay
* **Double-click to open**: The movie list now uses single-click to select and double-click to open, preventing accidental opens
* **Drag to move**: Drag movie rows onto a folder (including the root) to move them; the target folder is highlighted while dragging. Multi-selection moves the whole group, and existing names in the target folder are skipped
* **Folder management**: Create, rename, and delete folders, or create a movie inside a specific folder. Both folders and All Films can be set as the default location via right-click, marked with a star
* **Reuse BBS copy/paste**: Removed the custom "Copy" menu entry from the movie list; the original BBS clipboard is used directly
* **Fix list context-menu crash**: When the BBS-specific clipboard is unavailable, the system clipboard is used instead, preventing a crash caused by class-loading failure when opening the list context menu
* **Fix visibility button**: On the movie library home and other states without an open movie, the visibility button is disabled and F5 no longer opens the visibility menu
* **1.21.11 support**: The movie library rework is also available on Minecraft 1.21.11; builds pass for 1.20.1, 1.20.4, and 1.21.11

#### 3.5.8 (Gizmo T-key cycle + ignore picking override hotkey)
* **New Gizmo T-key cycle**: adds a "T-key Cycle" toggle under Settings → Gizmo Modifications (default off). When enabled, the model block editor's Gizmo defaults to translate mode; pressing G/S/R switches to the corresponding operation mode, pressing again restores the previous mode; pressing T cycles through translate → scale → rotate
* **New "Keep Original G/S/R" toggle**: when enabled, pressing G/S/R a second time does not restore the previous mode, keeping vanilla BBS direct-switch behavior
* **New ignore picking override hotkey**: in the model editor, holding E (remappable under the "Transformations" keybind category) while clicking a limb skips the bone picking-override redirection and selects the actual clicked bone; this key is passively detected and does not consume input events, so it can trigger alongside other bound functions

#### 3.5.7 (Limb face culling + pose panel layout + step keyframe direction fix)
* **New limb face culling toggle**: adds a per-bone "limb face culling" switch in the model config editor's bone panel, optimizing distant model render performance
* **Pose panel layout adjustment**: PBR collapsible section and bone texture button moved from the bottom of the panel to directly below the material tab for a more compact, intuitive layout
* **Fix Blockbench step keyframe interpolation direction**: Bedrock step keyframes are exported as `{"pre": before, "post": after}` transition pairs; BBS natively only reads `post`, degrading step into linear interpolation. Now per BBS's segment-interpolation rule (uses the first keyframe's interp), CONST is marked on the frame *before* the step frame, while the step frame's own `lerp_mode` (e.g. catmullrom) is preserved. In-game behavior now matches Blockbench
* **Auto-load animation files in action state editor**: selecting an animation in the action state editor auto-parses `model.animation.json` in the same directory, reads the loop field, and bakes pose tracks

#### 3.5.6 (Keybind conflict indicator + fixes)
* **New keybind conflict indicator toggle**: adds a "Keybind Conflict Indicator" option under BBS Enhancements (default off). When on, exact-duplicate keybinds on the keybinds settings page are highlighted in yellow with a yellow exclamation badge to the left of the input box; hovering the badge lists every action sharing that key, and clicking the badge jumps to the conflicting row (same-category scroll-to, cross-category auto-switches section then scrolls into place); left/right Shift, Ctrl and Alt are treated as equivalent
* **Default key for "Toggle previous camera mode" changed to Q**: moved from R to Q to avoid clashing with vanilla R; existing customized keybinds in saved profiles are unaffected
* **Fix JVM crash when exiting or switching worlds**: on disconnect, BBS released video textures by calling OpenGL functions such as `glDeleteTextures` directly on the Netty client IO thread, which has no current GL context. LWJGL then threw "No context is current" and aborted the JVM. Video texture deletion, film controller shutdown, and camera reset are now deferred to the render thread, so exiting a world no longer crashes
* **Fix Bedrock bare-number scale animations ignored**: fixes e.g. `"scale": 2` being silently dropped so bone scale animations did nothing; a single number is now applied uniformly to all three axes, and `"position": 0.5`, `"rotation": 90` are supported the same way

#### 3.5.5 (IK Target Constraint + BBS 2.7 Form Registration Fix)
* **New IK target cycle constraint toggle**: adds an "IK target cycle constraint" option under BBS Enhancements (default on). When on, IK targets cannot be bones on the same IK chain (vanilla behavior). When off, chain bones may be selected as IK targets for chained or cyclic constraints
* **Fix snow_actions disguised flight jitter**: restored action timeline frame propagation and backported debounce fixes; flying/flying-idle/swimming/riding state actions now play continuously, and non-looping actions no longer bounce on fade-out
* **Fix AAA particles and item spray disappearing from the disguise page on BBS 2.7**: BBS 2.7 changed resource-reload timing so startup-time reflective form injection was discarded by section rebuilds. FluidForm, AAAParticleForm, and ItemSprayForm are now mounted on every section rebuild
* **Fix auto-save preset button visual state**: the right-click "auto-save" button icon now syncs with the toggle state (off = gray, on = white); when no preset is selected, it falls back to the currently matching preset or the first preset

#### 3.5.4 (Physics limb fix + Lezy camera effect localization)
* Fixed physics limbs not following the wireframe
* Fixed snow_actions flight animation stuttering
* snow_actions now defaults to off; enable it in settings if needed
* Localized all keyframe track names for Lezy camera effect clips (color grade, cinematic, letterbox, vignette)
* Double-clicking BBS built-in clips and addon-provided clips (e.g. Lezy) opens the keyframe editor

#### 3.5.3 (Undo/redo + Premiere export fixes)
* Added undo/redo (Ctrl+Z / Ctrl+Y) to the model block preview dashboard; rapid consecutive edits are coalesced into a single step
* Fixed the F5 visibility menu in the movie editor; the shortcut is now rebindable
* Fixed position/rotation/scale input fields showing stale values after undo/redo
* Fixed WAV audio export to Premiere containing crackle, popping, and clipping
* Reset transform on multi-selected keyframes now only resets the primary keyframe
* Premiere export button shows/hides immediately when the setting changes, without requiring a restart

#### 3.5.2 (Pose PBR panel + BBS FS 2.7 adaptation)
* Pose editor gains a collapsible PBR panel with smoothness, metalness, subsurface scattering, emission, and normal/height (collapsed by default); the pose and limb tracks in the movie editor also gain one
* Material panel color/overlay-color right-click menu is now list-style, with a new "color palette" entry
* Adapted to BBS FS 2.7: fixed tick floating-point conversion and overlay splitting, removed the dead reset redirect, and added UnknownFormRenderer
* Restored the "export model as .bbs.json" entry in the new disguise right-click menu; fixed the replay edit button jumping to the model list; suppressed Mixin class-load warnings when BBS Together is absent

#### 3.5.1 (IRL localization completion)
* Completed localization of all IRLights 1.1.7 UI text and track names
* Compatibility fixes for IRL 1.1.7 method changes

#### 3.5.0 (BBSFS 2.6 adaptation)
* Adapted to BBSFS 2.6 and fixed startup/rendering crashes caused by Mixin target drift
* Completed track name localization for 2.6 material, IK, physics, and bone constraint tracks
* Fixed hidden disguise form broken by the 2.6 rendering-pipeline change
* Texture tween pixel dissolve gains flash and PBR emission support

#### 3.3.3
* Right-click a user model in the disguise page to open it in Blockbench (after setting Blockbench.exe path in Settings → Enhance UI); a `.bbmodel` project is preferred over `.geo.json` when present. The item stays grayed when the path is unset/invalid or the model is not `.geo.json`; built-in BBS models do not show it
* Movie editor: `R` toggles between the current and previous camera mode; the orbit controller is persistent, preserving camera angle, distance, and bound entity
* Filled in missing keyframe track translations for hotbar item slots, velocity vX/vY/vZ, VFX enhancements, fluid, PBR, camera clip, Mob, and item spray

#### 3.2.2
* Enchant glint: per-bone vanilla-style glint in the pose editor, with custom color/alpha and apply-to-children via right-click (not shown under Iris shaders)
* AAA particles: fixed depth-state pollution causing black-screen editor preview; added fallback rendering for textureless models; removed dead code
* Performance: optimized model-block opening lag via idle Dashboard warm-up, frame-split VAO baking, UI palette caching, Gizmo skip-redraw when idle, configurable render distance, and avoiding world reloads on global toggles
* Shift+W (select keyframes at current time) is integrated into UI keybind settings under "Keyframe Editor" and is remappable

#### 3.2.1
* Added 605 missing English keyframe track translations; fixed tracks still showing Chinese under English game language
* Fixed hardcoded Chinese in follow-orbit menu; language detection now prioritizes BBS's own setting

#### 3.2
* Disguise UI: list/grid toggle, Ctrl+scroll icon zoom, drag models into category folders to move files
* Fixed Blockbench Bedrock animations treating step keyframes as linear interpolation

#### 3.1.1
* Removed pose editor texture tint/whiten
* Fixed OrbitViewGizmo incorrectly hidden in vanilla track mode
* Follow track mode gains right-click menu support; hotfix removed Mixin BOM that crashed startup

#### 3.1
* Merged all bbs_snow (CML) features: fluid simulation, Particle Plus, PBR texture tiering, bone textures, Premiere export, three clip types, action overlay, Additive animation, mini windows
* Settings refactored into independent modules: BBS Enhancements, Enhanced UI, Item Spray, Gizmo Rework, CML Extensions, Export Enhancements
* Follow track supports XYZ axis direction selection

#### 3.0
* Renamed from BBS++ to BBS Cubed; collaboration release

#### 2.7.2
* Preset auto-save performance: debounced serialization, background disk writes, content comparison to skip redundant writes

#### 2.7.1
* Added model-block preset auto-save: enable via preset right-click menu on IK chain / physics bones / constraints / pose pages; 500ms debounce auto-writes

#### 2.7
* Merged all BBSPPP features: texture tweening (color / pixel dissolve / dissipate), 3D spread origin picker, audio subtitle export
* Refactored settings into an independent module

#### 2.6.3
* Added video disguise (requires MediaPlayer-BBS, Windows x64 only)
* Completed IRLights localization; fixed vfx shader errors and item spray conflicts

#### 2.6.x
* Pose frame enhancements: bone parameter brush, modified-bone orange indicator, skip current-frame key value, multi-select paste, tree bone list
* Improved destruction wand UX; fixed broken keyframe color bars
* Added audio output device switch listener to prevent muting

#### 2.5.x
* Merged tools plugin: structure disguise, shader curve fixes, sun/moon declination keyframes
* New movie library UI, BBS dedicated clipboard, Alt+scroll timeline behavior
* AAA particle window resizable and persisted; allow extending clip tracks
* Adapted to BBSFS 2.4; completed image disguise UV offset

#### 2.4.x
* Added item spray disguise with multiple items and emitter shapes; ongoing shadow and collision optimization
* New shader curve selection UI; world playback applies shader curves
* Improved undo history panel with configurable max steps

#### 2.3.x
* Added shader control button in movie editor (left-click toggle, right-click picker)
* Fixed clip drag snapping back; fixed playhead projectile veer
* Texture manager grid mode; ESC cancels hotkeys
* vfx plugin localization
