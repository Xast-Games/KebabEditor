package org.xast.kebab.surface;

import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.error.UnknownParamException;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.archetype.instance.NodeArchetype;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.utils.Maybe;

public record Room(
    Vec3 size,
    Mat4 world,
    Maybe<String> walls,
    Maybe<String> floor,
    Maybe<String> ceiling,
    Maybe<String> trim,
    float trimHeight
) {

    public static final String WALLS = "walls";
    public static final String FLOOR = "floor";
    public static final String CEILING = "ceiling";
    public static final String TRIM = "trim";
    public static final String TRIM_HEIGHT = "trim_height";
    public static final float WALL_LIMIT = 0.7f;

    public static Maybe<Room> of(SceneNode node) {
        Maybe<Greybox> volume = Greybox.of(node).filter(greybox -> greybox.shape() == GreyboxShape.BOX);
        if (volume.isNone()) {
            return Maybe.none();
        }
        for (NodeArchetype archetype : node.getArchetypes()) {
            if (archetype instanceof ArchetypeInstance instance && instance.archetypeId().equals(BuiltinArchetypes.ROOM)) {
                return Maybe.some(new Room(
                    volume.unwrap().size(),
                    node.worldMatrix(),
                    param(instance, WALLS),
                    param(instance, FLOOR),
                    param(instance, CEILING),
                    param(instance, TRIM),
                    Math.max(number(instance, TRIM_HEIGHT), 0f)
                ));
            }
        }
        return Maybe.none();
    }

    public boolean contains(Vec3 point) {
        Vec3 local = world.inverse().transformPoint(point).abs();
        Vec3 half = size.mul(0.5f);
        return local.getX() <= half.getX() && local.getY() <= half.getY() && local.getZ() <= half.getZ();
    }

    public float volume() {
        float scale = world.transformDirection(Vec3.unitX()).length();
        return size.getX() * size.getY() * size.getZ() * scale * scale * scale;
    }

    public float top() {
        return world.transformPoint(new Vec3(0f, size.getY() * 0.5f, 0f)).getY();
    }

    public Maybe<String> facing(Vec3 normal) {
        if (normal.getY() > WALL_LIMIT) {
            return floor;
        }
        if (normal.getY() < -WALL_LIMIT) {
            return ceiling;
        }
        return walls;
    }

    private static float number(ArchetypeInstance instance, String name) {
        try {
            return instance.get(name) instanceof Number value ? value.floatValue() : 0f;
        } catch (UnknownParamException e) {
            return 0f;
        }
    }

    private static Maybe<String> param(ArchetypeInstance instance, String name) {
        try {
            return Maybe.some(String.valueOf(instance.get(name))).filter(id -> !id.isEmpty());
        } catch (UnknownParamException e) {
            return Maybe.none();
        }
    }
}
