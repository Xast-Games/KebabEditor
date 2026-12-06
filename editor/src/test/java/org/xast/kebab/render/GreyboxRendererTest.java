package org.xast.kebab.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.math.Quat;
import org.xast.kebab.math.Transform;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.model.Meshes;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxFace;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.surface.Room;
import org.xast.kebab.surface.SurfaceLibrary;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.ObjectMapper;

class GreyboxRendererTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void wallsUnderATrimSplitIntoAnAnchoredBodyAndAFittedBand() throws Exception {
        Greybox wall = new Greybox(GreyboxShape.BOX, new Vec3(2, 4, 2));
        GreyboxRenderer.Looks looks = GreyboxRenderer.looks(wall, at(new Vec3(0, 0, 0)).worldMatrix(), List.of(room()), library());

        int front = GreyboxFace.FRONT.ordinal();
        assertEquals(
            List.of(
                new GreyboxRenderer.Band(Maybe.some("wallpaper"), GreyboxRenderer.BandFit.ANCHORED, new Meshes.SideBand(front, -0.5f, 0.375f, 3.5f, 0f)),
                new GreyboxRenderer.Band(Maybe.some("plaster"), GreyboxRenderer.BandFit.STRETCHED, new Meshes.SideBand(front, 0.375f, 0.5f, 1f, 0f))
            ),
            looks.bands()
        );
        assertEquals(Meshes.ALL_CUBE_FACES & ~(1 << front), looks.faces().values().stream().reduce(0, (a, b) -> a | b));
    }

    @Test
    void wallsBelowTheTrimKeepTheirWholeFaces() throws Exception {
        Greybox low = new Greybox(GreyboxShape.BOX, new Vec3(2, 1, 2));
        GreyboxRenderer.Looks looks = GreyboxRenderer.looks(low, at(new Vec3(0, -1, 0)).worldMatrix(), List.of(room()), library());

        assertTrue(looks.bands().isEmpty());
        assertFalse(looks.faces().isEmpty());
    }

    @Test
    void bandsAreCachedPerShape() {
        Meshes.SideBand band = new Meshes.SideBand(GreyboxFace.FRONT.ordinal(), -0.5f, 0.25f, 2f, 0f);
        assertTrue(Meshes.sideBand(band) == Meshes.sideBand(new Meshes.SideBand(GreyboxFace.FRONT.ordinal(), -0.5f, 0.25f, 2f, 0f)));
    }

    private static SurfaceLibrary library() throws Exception {
        String surfaces = "{ \"id\": \"wallpaper\", \"tile\": [1, 1], \"color\": \"wallpaper.jpg\" }, "
            + "{ \"id\": \"plaster\", \"tile\": [1, 0.5], \"color\": \"plaster.jpg\" }";
        return SurfaceLibrary.parse(MAPPER.readTree("{ \"surfaces\": [" + surfaces + "] }"), Path.of("assets"));
    }

    private static Room room() throws Exception {
        SceneNode node = at(new Vec3(0, 0, 3));
        new Greybox(GreyboxShape.BOX, new Vec3(4, 4, 4)).writeTo(node);
        ArchetypeInstance room = new ArchetypeInstance(BuiltinArchetypes.find(BuiltinArchetypes.ROOM).unwrap());
        room.set(Room.WALLS,       "wallpaper");
        room.set(Room.TRIM,        "plaster");
        room.set(Room.TRIM_HEIGHT, 0.5f);
        node.addArchetype(room);
        return Room.of(node).unwrap();
    }

    private static SceneNode at(Vec3 translation) {
        SceneNode node = new SceneNode("n");
        node.setTransform(new Transform(translation, Quat.identity(), 1f));
        return node;
    }
}
