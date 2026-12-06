package org.xast.kebab.surface;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.xast.kebab.archetype.ParamSpec;
import org.xast.kebab.archetype.ParamType;
import org.xast.kebab.archetype.error.UnknownParamException;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.archetype.instance.NodeArchetype;

import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxFace;
import org.xast.kebab.scene.model.Scene;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.utils.Maybe;

public final class SurfaceRules {

    public static final float ROOM_PROBE = 0.05f;

    private SurfaceRules() {}

    public static List<Room> rooms(Scene scene) {
        List<Room> rooms = new ArrayList<>();
        scene.traverse().forEach(node -> Room.of(node).ifSome(rooms::add));
        return rooms;
    }

    public static int uses(List<SceneNode> nodes, String id) {
        int uses = 0;
        for (SceneNode node : nodes) {
            Maybe<Greybox> greybox = Greybox.of(node);
            if (greybox.isSome()) {
                uses += greybox.unwrap().surface().isSomeAnd(id::equals) ? 1 : 0;
                uses += (int) greybox.unwrap().faces().values().stream().filter(id::equals).count();
            }
            for (NodeArchetype archetype : node.getArchetypes()) {
                if (archetype instanceof ArchetypeInstance instance) {
                    uses += uses(instance, id);
                }
            }
        }
        return uses;
    }

    private static int uses(ArchetypeInstance instance, String id) {
        int uses = 0;
        for (Map.Entry<String, ParamSpec> param : instance.getDefinition().getParams().entrySet()) {
            if (param.getValue().type() != ParamType.SURFACE) {
                continue;
            }
            try {
                uses += id.equals(instance.get(param.getKey())) ? 1 : 0;
            } catch (UnknownParamException e) {
                continue;
            }
        }
        return uses;
    }

    public static Maybe<String> faceSurface(
        Greybox greybox,
        GreyboxFace face,
        Mat4 nodeWorld,
        List<Room> rooms,
        SurfaceLibrary library
    ) {
        Maybe<String> own = greybox.faceSurface(face).filter(library::contains);
        if (own.isSome()) {
            return own;
        }

        Vec3 normal = worldNormal(face, nodeWorld);
        Maybe<String> fromRoom = enclosingRoom(greybox, face, nodeWorld, rooms)
            .andThen(room -> room.facing(normal))
            .filter(library::contains);
        if (fromRoom.isSome()) {
            return fromRoom;
        }

        return greybox.surface().filter(library::contains);
    }

    public static Maybe<Trim> faceTrim(
        Greybox greybox,
        GreyboxFace face,
        Mat4 nodeWorld,
        List<Room> rooms,
        SurfaceLibrary library
    ) {
        if (greybox.faceSurface(face).filter(library::contains).isSome()
            || Math.abs(worldNormal(face, nodeWorld).getY()) > Room.WALL_LIMIT) {
            return Maybe.none();
        }
        return enclosingRoom(greybox, face, nodeWorld, rooms)
            .filter(room -> room.trimHeight() > 0f)
            .andThen(room -> room.trim()
                .filter(library::contains)
                .map(surface -> new Trim(surface, room.walls().filter(library::contains), room.top(), room.trimHeight())));
    }

    private static Vec3 worldNormal(GreyboxFace face, Mat4 nodeWorld) {
        return nodeWorld.transformDirection(face.normal()).normalize();
    }

    private static Maybe<Room> enclosingRoom(Greybox greybox, GreyboxFace face, Mat4 nodeWorld, List<Room> rooms) {
        Vec3 center = nodeWorld.transformPoint(face.normal().mul(greybox.size()).mul(0.5f));
        Vec3 probe = center.add(worldNormal(face, nodeWorld).mul(ROOM_PROBE));
        return Maybe.fromOptional(rooms.stream()
            .filter(room -> room.contains(probe))
            .min(Comparator.comparingDouble(Room::volume)));
    }
}
