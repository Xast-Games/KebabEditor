package org.xast.kebab.render;

import java.nio.file.Path;
import java.util.List;

import org.xast.kebab.behavior.BehaviorContext;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Scene;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.surface.SurfaceLibrary;
import org.xast.kebab.utils.Maybe;

/** 
 * Everything a pass may read while drawing one frame. 
 * Built fresh every frame. 
 * */
public record RenderContext(
    Camera camera,
    Mat4 view,
    Mat4 projection,
    Mat4 viewProjection,
    int width,
    int height,
    Maybe<Scene> scene,
    Maybe<Path> sceneFile,
    Maybe<BehaviorContext> behaviors,
    List<SceneNode> selection,
    Maybe<PlacementPreview> placement,
    SurfaceLibrary surfaces
) {

    public static RenderContext of(
        Camera camera,
        int width,
        int height,
        Maybe<Scene> scene,
        Maybe<Path> sceneFile,
        Maybe<BehaviorContext> behaviors,
        List<SceneNode> selection,
        Maybe<PlacementPreview> placement,
        SurfaceLibrary surfaces
    ) {
        Mat4 view = camera.view();
        Mat4 projection = camera.projection(width / (float) Math.max(height, 1));

        return new RenderContext(
            camera,
            view,
            projection,
            projection.mul(view),
            width,
            height,
            scene,
            sceneFile,
            behaviors,
            List.copyOf(selection),
            placement,
            surfaces
        );
    }

    public boolean isSelected(SceneNode node) {
        return selection.contains(node);
    }

    public Vec3 cameraPosition() {
        return camera.getPosition().copy();
    }

    // Folder that relative asset paths in the scene are resolved against.
    public Maybe<Path> sceneDirectory() {
        return sceneFile.map(file -> file.toAbsolutePath().getParent());
    }
}
