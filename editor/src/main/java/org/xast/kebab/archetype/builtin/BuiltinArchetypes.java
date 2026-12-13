package org.xast.kebab.archetype.builtin;

import java.awt.Color;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.xast.kebab.archetype.ArchetypeIcon;
import org.xast.kebab.archetype.ParamType;
import org.xast.kebab.archetype.definition.ArchetypeDefinition;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.playtest.ActorSettings;
import org.xast.kebab.utils.Maybe;
import org.xast.kebab.utils.Params;

public final class BuiltinArchetypes {

    public static final String PREFAB_REF = "prefab_ref";
    public static final String MODEL_REF = "model_ref";
    public static final String DECAL = "decal";
    public static final String COLLIDER_BOX = "collider_box";
    public static final String COLLIDER_SPHERE = "collider_sphere";
    public static final String TRIGGER = "trigger";
    public static final String NO_VOLUME = "no_volume";
    public static final String POINT_LIGHT = "point_light";
    public static final String DIR_LIGHT = "dir_light";
    public static final String SPOT_LIGHT = "spot_light";
    public static final String SNAP_DISTANCE = "snap_distance";
    public static final String PLAYER_START = "player_start";
    public static final String ROOM = "room";

    /** Snap step used when a scene has no snap_distance object. */
    public static final float DEFAULT_SNAP_DISTANCE = 0.5f;

    private static final Map<String, ArchetypeDefinition> ALL = index(
        new ArchetypeDefinition(PREFAB_REF)
            .withDisplayName("Prefab Reference")
            .withSingle()
            .withParam("path", ParamType.REL_PATH),

        new ArchetypeDefinition(MODEL_REF)
            .withDisplayName("Model Reference")
            .withSingle()
            .withParam("path",     ParamType.REL_PATH)
            .withParam("lightmap", ParamType.BOOL, false),

        new ArchetypeDefinition(DECAL)
            .withDisplayName("Decal")
            .withSingle()
            .withParam("surface", ParamType.SURFACE, "")
            .withParam("width",   ParamType.FLOAT,   1.0f)
            .withParam("height",  ParamType.FLOAT,   1.0f)
            .withParam("blend",   ParamType.BOOL,    false),

        new ArchetypeDefinition(COLLIDER_BOX)
            .withDisplayName("Box Collider")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/cube.svg"))
            .withParam("size", ParamType.VEC3, Vec3.one())
            .withParam(Params.OFFSET, ParamType.VEC3, Vec3.zero()),

        new ArchetypeDefinition(COLLIDER_SPHERE)
            .withDisplayName("Sphere Collider")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/sphere.svg"))
            .withParam("radius", ParamType.FLOAT, 0.5f)
            .withParam(Params.OFFSET, ParamType.VEC3, Vec3.zero()),

        new ArchetypeDefinition(TRIGGER)
            .withDisplayName("Trigger")
            .withParam("size", ParamType.VEC3, Vec3.one())
            .withParam(Params.OFFSET, ParamType.VEC3, Vec3.zero()),

        new ArchetypeDefinition(NO_VOLUME)
            .withDisplayName("No Volume")
            .withSingle(),

        new ArchetypeDefinition(ROOM)
            .withDisplayName("Room")
            .withSingle()
            .withParam("walls",       ParamType.SURFACE, "")
            .withParam("floor",       ParamType.SURFACE, "")
            .withParam("ceiling",     ParamType.SURFACE, "")
            .withParam("trim",        ParamType.SURFACE, "")
            .withParam("trim_height", ParamType.FLOAT,   0.0f),

        new ArchetypeDefinition(POINT_LIGHT)
            .withDisplayName("Point Light")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/light.svg"))
            .withSingle()
            .withParam("color",     ParamType.COLOR, Color.WHITE)
            .withParam("intensity", ParamType.FLOAT, 1000.0f)
            .withParam("range",     ParamType.FLOAT, 10.0f)
            .withParam("shadows",   ParamType.BOOL,  false)
            .withParam("baked",     ParamType.BOOL,  true),

        new ArchetypeDefinition(DIR_LIGHT)
            .withDisplayName("Directional Light")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/sun.svg"))
            .withSingle()
            .withParam("color",     ParamType.COLOR, Color.WHITE)
            .withParam("intensity", ParamType.FLOAT, 1.0f)
            .withParam("shadows",   ParamType.BOOL,  false),

        new ArchetypeDefinition(SPOT_LIGHT)
            .withDisplayName("Spot Light")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/spotlight.svg"))
            .withSingle()
            .withParam("color",       ParamType.COLOR, Color.WHITE)
            .withParam("intensity",   ParamType.FLOAT, 1000.0f)
            .withParam("range",       ParamType.FLOAT, 10.0f)
            .withParam("inner_angle", ParamType.FLOAT, 25.0f)
            .withParam("outer_angle", ParamType.FLOAT, 35.0f)
            .withParam("shadows",     ParamType.BOOL,  false)
            .withParam("baked",       ParamType.BOOL,  true),

        // Where a playtest begins, and the metrics of the actor it spawns
        new ArchetypeDefinition(PLAYER_START)
            .withDisplayName("Player Start")
            .withIcon(new ArchetypeIcon.Bundled("archetypes/player.svg"))
            .withSingle()
            .withParam(ActorSettings.RUN_SPEED,   ParamType.FLOAT, ActorSettings.DEFAULT.runSpeed())
            .withParam(ActorSettings.JUMP_HEIGHT, ParamType.FLOAT, ActorSettings.DEFAULT.jumpHeight())
            .withParam(ActorSettings.GRAVITY,     ParamType.FLOAT, ActorSettings.DEFAULT.gravity())
            .withParam(ActorSettings.RADIUS,      ParamType.FLOAT, ActorSettings.DEFAULT.radius())
            .withParam(ActorSettings.HEIGHT,      ParamType.FLOAT, ActorSettings.DEFAULT.height()),

        // TODO: replace with "kebab-project.json" project settings
        // Placed in a level, its distance is the grid step for snapping in the viewport
        new ArchetypeDefinition(SNAP_DISTANCE)
            .withDisplayName("Snap Distance")
            .withSingle()
            .withParam("distance", ParamType.FLOAT, DEFAULT_SNAP_DISTANCE)
    );

    private BuiltinArchetypes() {}

    public static Map<String, ArchetypeDefinition> index(ArchetypeDefinition... defs) {
        Map<String, ArchetypeDefinition> map = new HashMap<>();
        for (ArchetypeDefinition def : defs) {
            map.put(def.getId(), def);
        }
        return map;
    }

    public static Collection<ArchetypeDefinition> all() {
        return ALL.values();
    }

    public static Maybe<ArchetypeDefinition> find(String id) {
        return Maybe.ofNullable(ALL.get(id));
    }
}
