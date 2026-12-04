package org.xast.kebab.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.ObjectMapper;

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
    void aProjectWithoutTheFileHasNoSurfaces() throws Exception {
        Path project = Files.writeString(root.resolve("kebab-project.json"), "{}");

        assertTrue(SurfaceLibrary.load(SurfaceLibrary.fileFor(project), root, MAPPER).isEmpty());
    }
}
