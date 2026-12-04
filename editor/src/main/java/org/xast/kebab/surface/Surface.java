package org.xast.kebab.surface;

import java.nio.file.Path;
import java.util.Objects;

import org.xast.kebab.utils.Maybe;

public record Surface(
    String id,
    String name,
    float tileWidth,
    float tileHeight,
    Path color,
    Maybe<Path> normal,
    Maybe<Path> roughness,
    Maybe<Path> occlusion
) {

    public Surface {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(normal, "normal");
        Objects.requireNonNull(roughness, "roughness");
        Objects.requireNonNull(occlusion, "occlusion");
        if (!(tileWidth > 0) || !(tileHeight > 0)) {
            throw new IllegalArgumentException("surface `" + id + "` needs a positive tile, got " + tileWidth + " x " + tileHeight);
        }
    }
}
