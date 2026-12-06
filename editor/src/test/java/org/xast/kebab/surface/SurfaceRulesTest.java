package org.xast.kebab.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.math.Quat;
import org.xast.kebab.math.Transform;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxFace;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.ObjectMapper;

class SurfaceRulesTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void facesTakeTheirOwnSurfaceThenTheRoomThenTheBox() throws Exception {
        SurfaceLibrary library = library();
        List<Room> rooms = List.of(room());
        Greybox wall = new Greybox(GreyboxShape.BOX, new Vec3(2, 2, 2))
            .withSurface(Maybe.some("brick"))
            .withFace(GreyboxFace.RIGHT, Maybe.some("plaster"))
            .withFace(GreyboxFace.LEFT, Maybe.some("missing"));
        SceneNode node = at(new Vec3(0, 0, 0));

        assertEquals(Maybe.some("plaster"), surface(wall, GreyboxFace.RIGHT, node, rooms, library));
        assertEquals(Maybe.some("wallpaper"), surface(wall, GreyboxFace.FRONT, node, rooms, library));
        assertEquals(Maybe.some("brick"), surface(wall, GreyboxFace.BACK, node, rooms, library));
        assertEquals(Maybe.some("brick"), surface(wall, GreyboxFace.LEFT, node, rooms, library));
    }

    @Test
    void floorsAndCeilingsFollowTheFaceDirection() throws Exception {
        SurfaceLibrary library = library();
        List<Room> rooms = List.of(room());
        Greybox slab = new Greybox(GreyboxShape.BOX, new Vec3(4, 0.5f, 4)).withSurface(Maybe.some("brick"));
        SceneNode below = at(new Vec3(0, -2, 3));

        assertEquals(Maybe.some("parquet"), surface(slab, GreyboxFace.TOP, below, rooms, library));
        assertEquals(Maybe.some("brick"), surface(slab, GreyboxFace.BOTTOM, below, rooms, library));
    }

    @Test
    void roomsNeedTheirArchetypeAndABox() throws Exception {
        SceneNode plain = at(new Vec3(0, 0, 0));
        new Greybox(GreyboxShape.BOX, new Vec3(1, 1, 1)).writeTo(plain);
        assertTrue(Room.of(plain).isNone());

        Room room = room();
        assertEquals(Maybe.some("wallpaper"), room.walls());
        assertTrue(room.ceiling().isNone());
        assertTrue(room.contains(new Vec3(0, 0, 4.9f)));
        assertTrue(!room.contains(new Vec3(0, 0, 5.1f)));
    }

    @Test
    void wallsInsideATrimmedRoomGetTheTrim() throws Exception {
        SurfaceLibrary library = library();
        List<Room> rooms = List.of(trimmedRoom("plaster", 0.5f));
        Greybox wall = new Greybox(GreyboxShape.BOX, new Vec3(2, 4, 2)).withFace(GreyboxFace.RIGHT, Maybe.some("brick"));
        SceneNode node = at(new Vec3(0, 0, 0));

        assertEquals(Maybe.some(new Trim("plaster", Maybe.some("wallpaper"), 2f, 0.5f)), trim(wall, GreyboxFace.FRONT, node, rooms, library));
        assertTrue(trim(wall, GreyboxFace.RIGHT, node, rooms, library).isNone());
        assertTrue(trim(wall, GreyboxFace.TOP, node, rooms, library).isNone());
        assertTrue(trim(wall, GreyboxFace.BACK, node, rooms, library).isNone());
    }

    @Test
    void trimsNeedAKnownSurfaceAndAHeight() throws Exception {
        SurfaceLibrary library = library();
        Greybox wall = new Greybox(GreyboxShape.BOX, new Vec3(2, 4, 2));
        SceneNode node = at(new Vec3(0, 0, 0));

        assertTrue(trim(wall, GreyboxFace.FRONT, node, List.of(trimmedRoom("missing", 0.5f)), library).isNone());
        assertTrue(trim(wall, GreyboxFace.FRONT, node, List.of(trimmedRoom("plaster", 0f)), library).isNone());
        assertTrue(trim(wall, GreyboxFace.FRONT, node, List.of(room()), library).isNone());
    }

    @Test
    void usesCountGreyboxesFacesAndSurfaceParams() throws Exception {
        SceneNode wall = at(new Vec3(0, 0, 0));
        new Greybox(GreyboxShape.BOX, new Vec3(1, 1, 1))
            .withSurface(Maybe.some("wallpaper"))
            .withFace(GreyboxFace.TOP, Maybe.some("wallpaper"))
            .withFace(GreyboxFace.LEFT, Maybe.some("brick"))
            .writeTo(wall);
        SceneNode room = at(new Vec3(0, 0, 3));
        new Greybox(GreyboxShape.BOX, new Vec3(4, 4, 4)).writeTo(room);
        ArchetypeInstance params = new ArchetypeInstance(BuiltinArchetypes.find(BuiltinArchetypes.ROOM).unwrap());
        params.set(Room.WALLS, "wallpaper");
        room.addArchetype(params);

        assertEquals(3, SurfaceRules.uses(List.of(wall, room), "wallpaper"));
        assertEquals(1, SurfaceRules.uses(List.of(wall, room), "brick"));
        assertEquals(0, SurfaceRules.uses(List.of(wall, room), "parquet"));
    }

    private static Maybe<String> surface(Greybox greybox, GreyboxFace face, SceneNode node, List<Room> rooms, SurfaceLibrary library) {
        return SurfaceRules.faceSurface(greybox, face, node.worldMatrix(), rooms, library);
    }

    private static Maybe<Trim> trim(Greybox greybox, GreyboxFace face, SceneNode node, List<Room> rooms, SurfaceLibrary library) {
        return SurfaceRules.faceTrim(greybox, face, node.worldMatrix(), rooms, library);
    }

    private static Room trimmedRoom(String trim, float height) throws Exception {
        SceneNode node = at(new Vec3(0, 0, 3));
        new Greybox(GreyboxShape.BOX, new Vec3(4, 4, 4)).writeTo(node);
        ArchetypeInstance room = new ArchetypeInstance(BuiltinArchetypes.find(BuiltinArchetypes.ROOM).unwrap());
        room.set(Room.WALLS,       "wallpaper");
        room.set(Room.TRIM,        trim);
        room.set(Room.TRIM_HEIGHT, height);
        node.addArchetype(room);
        return Room.of(node).unwrap();
    }

    private static SurfaceLibrary library() throws Exception {
        StringBuilder surfaces = new StringBuilder();
        for (String id : List.of("brick", "plaster", "wallpaper", "parquet")) {
            if (!surfaces.isEmpty()) {
                surfaces.append(", ");
            }
            surfaces.append("{ \"id\": \"").append(id).append("\", \"tile\": [1, 1], \"color\": \"").append(id).append(".jpg\" }");
        }
        return SurfaceLibrary.parse(MAPPER.readTree("{ \"surfaces\": [" + surfaces + "] }"), Path.of("assets"));
    }

    private static Room room() throws Exception {
        SceneNode node = at(new Vec3(0, 0, 3));
        new Greybox(GreyboxShape.BOX, new Vec3(4, 4, 4)).writeTo(node);
        ArchetypeInstance room = new ArchetypeInstance(BuiltinArchetypes.find(BuiltinArchetypes.ROOM).unwrap());
        room.set(Room.WALLS, "wallpaper");
        room.set(Room.FLOOR, "parquet");
        node.addArchetype(room);
        return Room.of(node).unwrap();
    }

    private static SceneNode at(Vec3 translation) {
        SceneNode node = new SceneNode("n");
        node.setTransform(new Transform(translation, Quat.identity(), 1f));
        return node;
    }
}
