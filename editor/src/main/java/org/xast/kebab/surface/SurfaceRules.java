package org.xast.kebab.surface;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxFace;
import org.xast.kebab.scene.model.Scene;
import org.xast.kebab.utils.Maybe;

public final class SurfaceRules {

    public static final float ROOM_PROBE = 0.05f;

    private SurfaceRules() {}

    public static List<Room> rooms(Scene scene) {
        List<Room> rooms = new ArrayList<>();
        scene.traverse().forEach(node -> Room.of(node).ifSome(rooms::add));
        return rooms;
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

        Vec3 normal = nodeWorld.transformDirection(face.normal()).normalize();
        Vec3 center = nodeWorld.transformPoint(face.normal().mul(greybox.size()).mul(0.5f));
        Vec3 probe = center.add(normal.mul(ROOM_PROBE));
        Maybe<String> fromRoom = Maybe.fromOptional(rooms.stream()
                .filter(room -> room.contains(probe))
                .min(Comparator.comparingDouble(Room::volume)))
            .andThen(room -> room.facing(normal))
            .filter(library::contains);
        if (fromRoom.isSome()) {
            return fromRoom;
        }

        return greybox.surface().filter(library::contains);
    }
}
