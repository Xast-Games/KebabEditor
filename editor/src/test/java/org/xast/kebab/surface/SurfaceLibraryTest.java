package org.xast.kebab.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

class SurfaceLibraryTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path root;

    @Test
    void surfacesResolveTheirTexturesUnderTheAssetRoot() throws Exception {
        SurfaceLibrary library = SurfaceLibrary.parse(MAPPER.readTree("""
            { "version": 1, "surfaces": [
              { "id": "plaster", "name": "Old plaster", "tile": [2.0, 1.5],
                "color": "surfaces/plaster/color.jpg", "normal": "surfaces/plaster/normal.jpg" }
            ] }
            """), root);

        Surface plaster = library.get("plaster").unwrap();
        assertEquals("Old plaster", plaster.name());
        assertEquals(2.0f, plaster.tileWidth());
        assertEquals(1.5f, plaster.tileHeight());
        assertEquals(root.resolve("surfaces/plaster/color.jpg").toAbsolutePath().normalize(), plaster.color());
        assertEquals(Maybe.some(root.resolve("surfaces/plaster/normal.jpg").toAbsolutePath().normalize()), plaster.normal());
        assertTrue(plaster.roughness().isNone());
        assertEquals(List.of("plaster"), library.ids());
    }

    @Test
    void brokenSurfacesAreSkippedAndTheRestStay() throws Exception {
        SurfaceLibrary library = SurfaceLibrary.parse(MAPPER.readTree("""
            { "version": 1, "surfaces": [
              { "id": "no_color", "tile": [1, 1] },
              { "id": "no_tile", "color": "a.jpg" },
              { "id": "flat_tile", "tile": [0, 1], "color": "a.jpg" },
              { "id": "outside", "tile": [1, 1], "color": "../a.jpg" },
              { "tile": [1, 1], "color": "a.jpg" },
              { "id": "brick", "tile": [1, 1], "color": "brick.jpg" }
            ] }
            """), root);

        assertEquals(List.of("brick"), library.ids());
        assertEquals("brick", library.get("brick").unwrap().name());
    }

    @Test
    void surfacesAreListedByNameIgnoringCase() throws Exception {
        SurfaceLibrary library = SurfaceLibrary.parse(MAPPER.readTree("""
            { "surfaces": [
              { "id": "z_tiles", "name": "bathroom tiles", "tile": [1, 1], "color": "a.jpg" },
              { "id": "a_plaster", "name": "Plaster", "tile": [1, 1], "color": "a.jpg" },
              { "id": "brick", "tile": [1, 1], "color": "a.jpg" }
            ] }
            """), root);

        assertEquals(List.of("z_tiles", "brick", "a_plaster"), library.ids());
    }

    @Test
    void anAddedSurfaceKeepsTheEntriesAlreadyInTheFile() throws Exception {
        JsonNode file = MAPPER.readTree("""
            { "version": 1, "surfaces": [
              { "id": "brick", "tile": [1, 1], "color": "brick.jpg", "note": "kept" },
              { "id": "broken" }
            ] }
            """);
        Surface plaster = new Surface(
            "plaster",
            "Old plaster",
            2f,
            1.5f,
            root.resolve("surfaces/plaster/color.jpg"),
            Maybe.some(root.resolve("surfaces/plaster/normal.jpg")),
            Maybe.none(),
            Maybe.none()
        );

        JsonNode saved = SurfaceLibrary.adding(file, plaster, root);

        assertEquals(3, saved.path("surfaces").size());
        assertEquals("kept", saved.path("surfaces").get(0).path("note").asText());
        assertEquals("broken", saved.path("surfaces").get(1).path("id").asText());
        JsonNode added = saved.path("surfaces").get(2);
        assertEquals("Old plaster", added.path("name").asText());
        assertEquals(1.5f, added.path("tile").get(1).floatValue());
        assertEquals("surfaces/plaster/color.jpg", added.path("color").asText());
        assertEquals("surfaces/plaster/normal.jpg", added.path("normal").asText());
        assertTrue(added.path("roughness").isMissingNode());
        assertEquals(List.of("brick", "plaster"), SurfaceLibrary.parse(saved, root).ids());
    }

    @Test
    void addingASurfaceToNoFileStartsOne() throws Exception {
        Surface brick = new Surface("brick", "Brick", 1f, 1f, root.resolve("brick.jpg"), Maybe.none(), Maybe.none(), Maybe.none());

        JsonNode saved = SurfaceLibrary.adding(MissingNode.getInstance(), brick, root);

        assertEquals(1, saved.path("version").intValue());
        assertEquals(List.of("brick"), SurfaceLibrary.parse(saved, root).ids());
    }

    @Test
    void anAddedSurfaceMustHaveANewIdAndStayInsideTheProject() throws Exception {
        JsonNode file = MAPPER.readTree("{ \"surfaces\": [ { \"id\": \"brick\" } ] }");
        Surface brick = new Surface("brick", "Brick", 1f, 1f, root.resolve("brick.jpg"), Maybe.none(), Maybe.none(), Maybe.none());
        Surface outside = new Surface("outside", "Outside", 1f, 1f, root.resolveSibling("a.jpg"), Maybe.none(), Maybe.none(), Maybe.none());

        assertThrows(IOException.class, () -> SurfaceLibrary.adding(file, brick, root));
        assertThrows(IOException.class, () -> SurfaceLibrary.adding(file, outside, root));
    }

    @Test
    void anEditedSurfaceKeepsItsPlaceAndUnknownFields() throws Exception {
        JsonNode file = MAPPER.readTree("""
            { "surfaces": [
              { "id": "brick", "tile": [1, 1], "color": "brick.jpg", "normal": "brick_n.jpg", "note": "kept" },
              { "id": "plaster", "tile": [1, 1], "color": "plaster.jpg" }
            ] }
            """);
        Surface brick = new Surface("brick", "Red brick", 3f, 1f, root.resolve("red.jpg"), Maybe.none(), Maybe.none(), Maybe.none());

        JsonNode saved = SurfaceLibrary.replacing(file, brick, root);

        JsonNode edited = saved.path("surfaces").get(0);
        assertEquals("Red brick", edited.path("name").asText());
        assertEquals("red.jpg", edited.path("color").asText());
        assertTrue(edited.path("normal").isMissingNode());
        assertEquals("kept", edited.path("note").asText());
        assertEquals("plaster", saved.path("surfaces").get(1).path("id").asText());
    }

    @Test
    void reliefIsSavedAndReadBack() throws Exception {
        Surface brick = new Surface("brick", "Brick", 1f, 1f, root.resolve("brick.jpg"), Maybe.none(), Maybe.none(), Maybe.none(), Maybe.some(root.resolve("brick_h.jpg")), 0.04f);

        JsonNode saved = SurfaceLibrary.adding(MissingNode.getInstance(), brick, root);
        Surface read = SurfaceLibrary.parse(saved, root).get("brick").unwrap();

        assertEquals("brick_h.jpg", saved.path("surfaces").get(0).path("height").asText());
        assertEquals(Maybe.some(root.resolve("brick_h.jpg").toAbsolutePath().normalize()), read.height());
        assertEquals(0.04f, read.depth());
    }

    @Test
    void surfacesWithoutDepthUseTheDefault() throws Exception {
        SurfaceLibrary library = SurfaceLibrary.parse(MAPPER.readTree("""
            { "surfaces": [ { "id": "brick", "tile": [1, 1], "color": "brick.jpg", "height": "brick_h.jpg" } ] }
            """), root);

        assertEquals(Surface.DEFAULT_DEPTH, library.get("brick").unwrap().depth());
    }

    @Test
    void anEditedSurfaceWithoutHeightDropsItsRelief() throws Exception {
        JsonNode file = MAPPER.readTree("""
            { "surfaces": [ { "id": "brick", "tile": [1, 1], "color": "brick.jpg", "height": "brick_h.jpg", "depth": 0.1 } ] }
            """);
        Surface brick = new Surface("brick", "Brick", 1f, 1f, root.resolve("brick.jpg"), Maybe.none(), Maybe.none(), Maybe.none());

        JsonNode edited = SurfaceLibrary.replacing(file, brick, root).path("surfaces").get(0);

        assertTrue(edited.path("height").isMissingNode());
        assertTrue(edited.path("depth").isMissingNode());
    }

    @Test
    void aRemovedSurfaceLeavesTheOthers() throws Exception {
        JsonNode file = MAPPER.readTree("""
            { "surfaces": [
              { "id": "brick", "tile": [1, 1], "color": "brick.jpg" },
              { "id": "plaster", "tile": [1, 1], "color": "plaster.jpg" }
            ] }
            """);

        JsonNode saved = SurfaceLibrary.removing(file, "brick");

        assertEquals(List.of("plaster"), SurfaceLibrary.parse(saved, root).ids());
        assertThrows(IOException.class, () -> SurfaceLibrary.removing(saved, "brick"));
    }

    @Test
    void aProjectWithoutTheFileHasNoSurfaces() throws Exception {
        Path project = Files.writeString(root.resolve("kebab-project.json"), "{}");

        assertTrue(SurfaceLibrary.load(SurfaceLibrary.fileFor(project), root, MAPPER).isEmpty());
    }
}
