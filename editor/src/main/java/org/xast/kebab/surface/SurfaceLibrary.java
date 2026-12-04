package org.xast.kebab.surface;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.xast.kebab.logging.LogService;
import org.xast.kebab.project.ProjectAssets;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class SurfaceLibrary {

    public static final String FILE = "surfaces.json";
    public static final SurfaceLibrary EMPTY = new SurfaceLibrary(Map.of());

    private final Map<String, Surface> surfaces;

    public SurfaceLibrary(Map<String, Surface> surfaces) {
        this.surfaces = Collections.unmodifiableMap(new LinkedHashMap<>(surfaces));
    }

    public static Path fileFor(Path projectFile) {
        return projectFile.toAbsolutePath().resolveSibling(FILE);
    }

    public static SurfaceLibrary load(Path file, Path assetRoot, ObjectMapper mapper) {
        if (!Files.isRegularFile(file)) {
            return EMPTY;
        }
        try {
            return parse(mapper.readTree(Files.readString(file)), assetRoot);
        } catch (IOException e) {
            LogService.get().warn("Cannot read " + file + ": " + e.getMessage());
            return EMPTY;
        }
    }

    public static SurfaceLibrary parse(JsonNode json, Path assetRoot) {
        Map<String, Surface> surfaces = new LinkedHashMap<>();
        for (JsonNode entry : json.path("surfaces")) {
            String id = entry.path("id").asText("");
            try {
                surfaces.put(id, surface(entry, id, assetRoot));
            } catch (IOException | IllegalArgumentException e) {
                LogService.get().warn("Surface `" + id + "` is skipped: " + e.getMessage());
            }
        }
        return new SurfaceLibrary(surfaces);
    }

    public Maybe<Surface> get(String id) {
        return Maybe.ofNullable(surfaces.get(id));
    }

    public boolean contains(String id) {
        return surfaces.containsKey(id);
    }

    public List<String> ids() {
        List<String> ids = new ArrayList<>(surfaces.keySet());
        Collections.sort(ids);
        return ids;
    }

    public boolean isEmpty() {
        return surfaces.isEmpty();
    }

    private static Surface surface(JsonNode entry, String id, Path assetRoot) throws IOException {
        if (id.isEmpty()) {
            throw new IOException("it has no id");
        }
        JsonNode tile = entry.path("tile");
        if (!tile.isArray() || tile.size() != 2 || !tile.get(0).isNumber() || !tile.get(1).isNumber()) {
            throw new IOException("`tile` must be two numbers");
        }
        if (!entry.path("color").isTextual()) {
            throw new IOException("`color` is required");
        }
        String name = entry.path("name").asText("");
        return new Surface(
            id,
            name.isEmpty() ? id : name,
            tile.get(0).floatValue(),
            tile.get(1).floatValue(),
            ProjectAssets.resolveInside(assetRoot, entry.path("color").textValue()),
            optional(entry, "normal", assetRoot),
            optional(entry, "roughness", assetRoot),
            optional(entry, "occlusion", assetRoot)
        );
    }

    private static Maybe<Path> optional(JsonNode entry, String key, Path assetRoot) throws IOException {
        JsonNode value = entry.path(key);
        if (value.isMissingNode() || value.isNull()) {
            return Maybe.none();
        }
        if (!value.isTextual()) {
            throw new IOException("`" + key + "` must be a path");
        }
        return Maybe.some(ProjectAssets.resolveInside(assetRoot, value.textValue()));
    }
}
