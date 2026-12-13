package org.xast.kebab.behavior;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.xast.kebab.scene.resolve.ModelResolver;
import org.xast.kebab.scene.resolve.PrefabResolver;
import org.xast.kebab.surface.SurfaceLibrary;

public record BehaviorContext(
    ModelResolver models,
    PrefabResolver prefabs,
    Path scene,
    List<Path> prefabChain,
    SurfaceLibrary surfaces
) {

    public static final int MAX_PREFAB_DEPTH = 16;

    public BehaviorContext {
        Objects.requireNonNull(models, "models");
        Objects.requireNonNull(prefabs, "prefabs");
        Objects.requireNonNull(scene, "scene");
        scene = scene.toAbsolutePath().normalize();
        prefabChain = List.copyOf(prefabChain);
        Objects.requireNonNull(surfaces, "surfaces");
    }

    public BehaviorContext(ModelResolver models, PrefabResolver prefabs, Path scene) {
        this(models, prefabs, scene, SurfaceLibrary.EMPTY);
    }

    public BehaviorContext(ModelResolver models, PrefabResolver prefabs, Path scene, SurfaceLibrary surfaces) {
        this(models, prefabs, scene, List.of(scene.toAbsolutePath().normalize()), surfaces);
    }

    public BehaviorContext within(Path prefabFile) {
        List<Path> chain = new ArrayList<>(prefabChain);
        chain.add(prefabFile.toAbsolutePath().normalize());

        return new BehaviorContext(models, prefabs, prefabFile, chain, surfaces);
    }

    public boolean isActive(Path file) {
        return prefabChain.contains(file.toAbsolutePath().normalize());
    }

    public boolean isTooDeep() {
        return prefabChain.size() > MAX_PREFAB_DEPTH;
    }
}
