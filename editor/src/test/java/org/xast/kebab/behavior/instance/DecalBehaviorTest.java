package org.xast.kebab.behavior.instance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.EPS;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.instanceOf;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.nodeAt;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.behavior.BehaviorContext;
import org.xast.kebab.behavior.Drawable;
import org.xast.kebab.math.Aabb;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.model.AlphaMode;
import org.xast.kebab.model.GizmoShape;
import org.xast.kebab.model.Meshes;
import org.xast.kebab.model.TextureSlot;

class DecalBehaviorTest {

    @TempDir
    Path project;

    private final DecalBehavior behavior = new DecalBehavior();

    private BehaviorContext context() throws Exception {
        Path scene = project.resolve("level.gltf");
        Files.write(scene, new byte[] { 1 });
        Files.createDirectories(project.resolve("posters"));
        Files.write(project.resolve("posters/cat.png"), new byte[] { 1 });

        return new BehaviorContext(BehaviorTestSupport.CONTEXT.models(), BehaviorTestSupport.NO_PREFABS, scene);
    }

    private static ArchetypeInstance decal(String texture, float width, float height) throws Exception {
        ArchetypeInstance instance = instanceOf(BuiltinArchetypes.DECAL);
        instance.set("texture", texture);
        instance.set("width", width);
        instance.set("height", height);

        return instance;
    }

    @Test
    void drawsTheTextureJustInFrontOfTheNode() throws Exception {
        List<Drawable> drawables = behavior.drawableObjects(nodeAt(new Vec3(1, 2, 3), 1f), decal("posters/cat.png", 2f, 1f), context());

        assertEquals(1, drawables.size());
        Drawable drawable = drawables.get(0);
        assertSame(Meshes.QUAD, drawable.mesh());
        assertEquals(AlphaMode.BLEND, drawable.material().alpha());
        TextureSlot.Ref texture = assertInstanceOf(TextureSlot.Ref.class, drawable.material().baseTexture());
        assertEquals(project.resolve("posters/cat.png").toAbsolutePath().normalize(), texture.texture().path());
        Vec3 corner = drawable.world().transformPoint(new Vec3(0.5f, 0.5f, 0f));
        assertTrue(corner.approxEquals(new Vec3(2f, 2.5f, 3.003f), EPS), corner.toString());
    }

    @Test
    void boundsAndSelectionFollowTheSize() throws Exception {
        ArchetypeInstance poster = decal("posters/cat.png", 2f, 1f);

        Aabb bounds = behavior.bounds(nodeAt(new Vec3(1, 2, 3), 1f), poster, context()).unwrap();
        GizmoShape shape = behavior.gizmoSelectionShape(nodeAt(Vec3.zero(), 1f), poster, context()).unwrap();

        assertEquals(0f, bounds.getMinX(), EPS);
        assertEquals(2f, bounds.getMaxX(), EPS);
        assertEquals(1.5f, bounds.getMinY(), EPS);
        assertEquals(2.5f, bounds.getMaxY(), EPS);
        GizmoShape.GizmoBox box = assertInstanceOf(GizmoShape.GizmoBox.class, shape);
        assertEquals(2f, box.size().getX(), EPS);
        assertEquals(1f, box.size().getY(), EPS);
    }

    @Test
    void missingTexturesAreDrawnAsMissingAndReported() throws Exception {
        ArchetypeInstance gone = decal("posters/dog.png", 1f, 1f);

        List<Drawable> drawables = behavior.drawableObjects(nodeAt(Vec3.zero(), 1f), gone, context());
        var problems = behavior.validate(nodeAt(Vec3.zero(), 1f), gone, context());

        TextureSlot.Missing missing = assertInstanceOf(TextureSlot.Missing.class, drawables.get(0).material().baseTexture());
        assertTrue(missing.reason().contains("not found"), missing.reason());
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).getMessage().startsWith("decal:"), problems.get(0).getMessage());
    }

    @Test
    void aNewDecalAsksForATexture() throws Exception {
        var problems = behavior.validate(nodeAt(Vec3.zero(), 1f), instanceOf(BuiltinArchetypes.DECAL), context());

        assertEquals(1, problems.size());
        assertTrue(problems.get(0).getMessage().contains("no texture"), problems.get(0).getMessage());
    }

    @Test
    void flatDecalsDrawNothingAndAreReported() throws Exception {
        ArchetypeInstance flat = decal("posters/cat.png", 1f, 0f);

        assertTrue(behavior.drawableObjects(nodeAt(Vec3.zero(), 1f), flat, context()).isEmpty());
        assertTrue(behavior.bounds(nodeAt(Vec3.zero(), 1f), flat, context()).isNone());
        assertTrue(behavior.validate(nodeAt(Vec3.zero(), 1f), flat, context())
            .stream()
            .anyMatch(problem -> problem.getMessage().contains("positive")));
    }
}
