+++
title = "Built-in archetypes"
description = "The archetypes that ship with the editor."
weight = 20
template = "docs/page.html"

[extra]
lead = 'Ids, parameters and defaults of the built-in archetypes.'
toc = true
top = false
+++

| Id | Single | Parameters (default) |
|---|---|---|
| `model_ref` | yes | `path`, `lightmap` (false) |
| `prefab_ref` | yes | `path` |
| `decal` | yes | `surface` (""), `width` (1), `height` (1), `blend` (false) |
| `collider_box` | no | `size` (1, 1, 1) |
| `collider_sphere` | no | `radius` (0.5) |
| `trigger` | no | `size` (1, 1, 1) |
| `no_volume` | yes | none |
| `room` | yes | `walls` (""), `floor` (""), `ceiling` (""), `trim` (""), `trim_height` (0.0) |
| `point_light` | yes | `color` (white), `intensity` (1000), `range` (10), `shadows` (false), `baked` (true) |
| `dir_light` | yes | `color` (white), `intensity` (1), `shadows` (false) |
| `spot_light` | yes | `color` (white), `intensity` (1000), `range` (10), `inner_angle` (25), `outer_angle` (35), `shadows` (false), `baked` (true) |
| `player_start` | yes | `run_speed` (6), `jump_height` (1.5), `gravity` (25), `radius` (0.35), `height` (1.8) |
| `snap_distance` | yes | `distance` (0.5) |

## Notes

- `model_ref` draws a glTF model in place of the object. `prefab_ref` draws a whole other scene file, and prefabs that contain themselves are rejected.
- A `prefab_ref` object may carry your own archetypes, which is where the settings of one placed copy go, such as the key of one door; the prefab's own objects are the same in every copy. Built-in archetypes and a greybox on that object are reported as problems.
- Missing models and textures are shown as a visible placeholder.
- `room` gives surfaces from `surfaces.json` to the greybox faces that look into it. `walls`, `floor`, `ceiling` and `trim` are surface parameters, picked from a list in the Inspector; `trim_height` is the height of the trim band along the top of the walls, in metres. Its volume is a box greybox on the same object, usually with `no_volume`. See [Project files](../project-files/#surfaces).
- `decal` draws a surface from `surfaces.json`, such as a poster, a rug or a stain, stretched once over a `width` by `height` metre rectangle; its normal, roughness and occlusion maps are used too, and its tile is ignored. The picture faces the node's local +Z. In the engine it clings to the greybox face it looks out of when its centre is within 10 cm of that face, and takes that face's baked light. Elsewhere it hangs where it is placed. A decal takes the light of the face under its centre, so keep it from spanning two greyboxes.
- By default a decal cuts out the pixels whose colour map alpha is below one half. With `blend` on it mixes with what is behind by that alpha instead, which suits soft stains and dirt; a blended decal casts no shadow.
- `lightmap` on `model_ref` gives the model its own lightmap: the engine unwraps it when the model loads and bakes it with the rooms. Turn it on only for large static geometry. Scenes saved before this parameter open with it off.
- `baked` on `point_light` and `spot_light` marks a static lamp whose light goes into the lightmap. Turn it off for lamps that move, flicker or switch on and off; scenes saved before this parameter open with it on.
- `collider_box` and `trigger` are sized in the object's local space and follow its transform.
- `no_volume` hides the object's greybox in the viewport and makes it not solid in a playtest. Unlike a trigger it reports nothing. Turn on **View > Render No Volume** to see such greyboxes as wireframes and click them; a selected one is always outlined.
