+++
title = "Project files"
description = "File formats used by a project."
weight = 30
template = "docs/page.html"

[extra]
lead = 'kebab-project.json, the scene file, archetypes.json and surfaces.json.'
toc = true
top = false
+++

## Scene file

A standard glTF 2.0 file. Archetype instances live under `extras.kebab` on each node:

```json
{
  "name": "Lamp",
  "translation": [0, 3, 0],
  "extras": {
    "kebab": {
      "archetypes": [
        { "id": "point_light",
          "params": { "color": "(1.0, 0.5, 0.0)", "intensity": 1000.0, "range": 6.0 } }
      ]
    }
  }
}
```

A greybox is stored as `extras.kebab.greybox` with a `shape` (`box` or `sphere`), a `size` (`[x, y, z]`), a `pattern` (1 to 13) and a `color` (`dark`, `light`, `green`, `orange`, `purple` or `red`). A missing `pattern` or `color` means pattern 1 in orange. Greyboxes saved with an `[r, g, b, a]` colour, before the prototype textures, open with the closest of the six colours and pattern 1, and are saved in the new form.

### Surfaces

A greybox can also name a `surface` from `surfaces.json`, and give single faces of a box their own surface in `faces`:

```json
"greybox": {
  "shape": "box",
  "size": [6.0, 3.0, 0.5],
  "pattern": 1,
  "color": "orange",
  "surface": "brick_red",
  "faces": { "+z": "plaster_old" }
}
```

Faces are named after the node's local axes: `+x`, `-x`, `+y`, `-y`, `+z` and `-z`, so a face keeps its surface when the node is moved or rotated. A sphere has no faces and only uses `surface`. The `pattern` and `color` stay and are drawn when a greybox has no surface or its textures are missing.

A `room` archetype gives surfaces to the faces that look into it. Its volume is a box greybox on the same node, marked `no_volume`, the same way locations use their greybox:

```json
"archetypes": [
  { "id": "room", "params": { "walls": "plaster_old", "floor": "parquet", "ceiling": "whitewash" } },
  { "id": "no_volume", "params": {} }
]
```

An empty string leaves that part unset. A face pointing up is a floor, a face pointing down is a ceiling, anything else is a wall. When rooms overlap, the smaller one wins, so a closet inside a hall keeps its own surfaces.

A face gets its surface from the first of these that has one:

1. the greybox's `faces` entry for that face;
2. the room that a point 5 cm in front of the face falls into;
3. the greybox's `surface`;
4. the prototype texture from `pattern` and `color`.

A surface id that is not in `surfaces.json`, or whose textures cannot be read, is reported in the Logs panel and skipped.

A room can also have a trim: a band along the top of its walls, such as bricks with damp stains under the ceiling. `trim` is the surface of the band and `trim_height` is its height in metres. Wall faces inside the room are split where the band starts. The band shows the whole trim texture once from top to bottom, and the walls below it repeat from that line downwards, so the two textures meet without a seam:

```json
{ "id": "room", "params": { "walls": "brick_body", "trim": "brick_trim", "trim_height": 0.6 } }
```

The trim and the walls should have the same tile width, so their columns line up. Faces with a surface of their own in `faces`, floors and ceilings are not split. A `trim_height` of 0 or an empty `trim` turns the band off.

## archetypes.json

Your own archetype definitions, next to `kebab-project.json` and shared by all scenes and prefabs of the project. A project without `kebab-project.json` keeps it next to its scene. Each has an id, a display name, an optional icon, a `single` flag and typed parameters with defaults.

## surfaces.json

The project's surfaces, next to `kebab-project.json` and shared by all scenes. Each surface is a set of textures that repeats over a greybox face, starting from world positions so that neighbouring boxes line up:

```json
{
  "version": 1,
  "surfaces": [
    {
      "id": "plaster_old",
      "name": "Old plaster",
      "tile": [2.0, 2.0],
      "color": "assets/surfaces/plaster_old/color.jpg",
      "normal": "assets/surfaces/plaster_old/normal.jpg",
      "roughness": "assets/surfaces/plaster_old/roughness.jpg",
      "occlusion": "assets/surfaces/plaster_old/occlusion.jpg",
      "height": "assets/surfaces/plaster_old/height.jpg",
      "depth": 0.02
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `id` | What greyboxes and rooms refer to |
| `name` | Shown in the editor |
| `tile` | Metres covered by one repeat of the textures, across and up the face |
| `color` | Base colour texture. Required |
| `normal`, `roughness`, `occlusion` | Optional. Missing ones use flat, neutral values |
| `height` | Optional. A greyscale relief map, white is high. The engine shifts the textures with it (parallax occlusion mapping), so bricks and tiles look sunk in when seen at an angle |
| `depth` | How deep the relief goes, in metres, from white to black. Defaults to `0.02`. Used only with `height` |

Texture paths are relative to `assetRoot`.

**Project > Manage surfaces** lists the surfaces by name and creates, edits, duplicates and deletes them without editing the file by hand. You pick each texture yourself; for a new surface the id and name are suggested from the folder of the colour texture. An id cannot be changed after it is created, since scenes refer to it. Entries the editor does not touch, and fields it does not know, are left as they are. After editing the file in a text editor, press **Reload from file** in the same window.

## kebab-project.json

| Field | Meaning |
|---|---|
| `version` | Always `1` |
| `assetRoot` | The explorer root, relative to the folder containing the file |
| `assetFolders` | Folders shown under the root, relative to `assetRoot` |
| `scenes` | Scene files that open as editable scenes, relative to `assetRoot`. The first existing one opens with the project. **File > New scene** adds to it |
| `scenesFolder` | Where **File > New scene** puts scenes by default, relative to `assetRoot`; `"."` is `assetRoot` itself. Optional, `"scenes"` when missing |

All paths must stay inside the project. `kebab-project.json` is the file you open with **File > Open project**.
