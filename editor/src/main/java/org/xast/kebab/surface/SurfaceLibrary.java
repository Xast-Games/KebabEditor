package org.xast.kebab.surface;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.xast.kebab.logging.LogService;
import org.xast.kebab.project.ProjectAssets;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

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

    public static ObjectNode adding(JsonNode file, Surface surface, Path assetRoot) throws IOException {
        ObjectNode root = copyOf(file);
        ArrayNode list = list(root);
        if (indexOf(list, surface.id()) >= 0) {
            throw new IOException("A surface with the id `" + surface.id() + "` already exists");
        }
        fill(list.addObject(), surface, assetRoot);
        return root;
    }

    public static ObjectNode replacing(JsonNode file, Surface surface, Path assetRoot) throws IOException {
        ObjectNode root = copyOf(file);
        ArrayNode list = list(root);
        int index = indexOf(list, surface.id());
        if (index < 0) {
            throw new IOException("There is no surface `" + surface.id() + "` in " + FILE);
        }
        ObjectNode entry = list.get(index) instanceof ObjectNode object ? object : JsonNodeFactory.instance.objectNode();
        entry.remove(List.of("normal", "roughness", "occlusion", "height", "depth"));
        fill(entry, surface, assetRoot);
        list.set(index, entry);
        return root;
    }

    public static ObjectNode removing(JsonNode file, String id) throws IOException {
        ObjectNode root = copyOf(file);
        ArrayNode list = list(root);
        int index = indexOf(list, id);
        if (index < 0) {
            throw new IOException("There is no surface `" + id + "` in " + FILE);
        }
        list.remove(index);
        return root;
    }

    private static ObjectNode copyOf(JsonNode file) {
        ObjectNode root = file instanceof ObjectNode object ? object.deepCopy() : JsonNodeFactory.instance.objectNode();
        if (!root.has("version")) {
            root.put("version", 1);
        }
        return root;
    }

    private static ArrayNode list(ObjectNode root) throws IOException {
        JsonNode existing = root.path("surfaces");
        if (existing.isMissingNode()) {
            return root.putArray("surfaces");
        }
        if (existing instanceof ArrayNode array) {
            return array;
        }
        throw new IOException("`surfaces` is not a list");
    }

    private static int indexOf(ArrayNode list, String id) {
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.get(i).path("id").asText(""))) {
                return i;
            }
        }
        return -1;
    }

    private static void fill(ObjectNode entry, Surface surface, Path assetRoot) throws IOException {
        entry.put("id", surface.id());
        entry.put("name", surface.name());
        entry.putArray("tile").add(surface.tileWidth()).add(surface.tileHeight());
        entry.put("color", relative(assetRoot, surface.color()));
        if (surface.normal().isSome()) {
            entry.put("normal", relative(assetRoot, surface.normal().unwrap()));
        }
        if (surface.roughness().isSome()) {
            entry.put("roughness", relative(assetRoot, surface.roughness().unwrap()));
        }
        if (surface.occlusion().isSome()) {
            entry.put("occlusion", relative(assetRoot, surface.occlusion().unwrap()));
        }
        if (surface.height().isSome()) {
            entry.put("height", relative(assetRoot, surface.height().unwrap()));
            entry.put("depth", surface.depth());
        }
    }

    public static String relative(Path assetRoot, Path file) throws IOException {
        Path root = assetRoot.toAbsolutePath().normalize();
        Path path = file.toAbsolutePath().normalize();
        ProjectAssets.requireInside(root, path);
        return root.relativize(path).toString().replace('\\', '/');
    }

    public Maybe<Surface> get(String id) {
        return Maybe.ofNullable(surfaces.get(id));
    }

    public boolean contains(String id) {
        return surfaces.containsKey(id);
    }

    public List<String> ids() {
        return surfaces.values()
            .stream()
            .sorted(Comparator.comparing(Surface::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Surface::id))
            .map(Surface::id)
            .toList();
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
            optional(entry, "occlusion", assetRoot),
            optional(entry, "height", assetRoot),
            depth(entry)
        );
    }

    private static float depth(JsonNode entry) throws IOException {
        JsonNode value = entry.path("depth");
        if (value.isMissingNode() || value.isNull()) {
            return Surface.DEFAULT_DEPTH;
        }
        if (!value.isNumber()) {
            throw new IOException("`depth` must be a number");
        }
        return Math.max(value.floatValue(), 0f);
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
