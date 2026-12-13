package org.xast.kebab.behavior.instance;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.behavior.ArchetypeBehavior;
import org.xast.kebab.behavior.BehaviorContext;
import org.xast.kebab.behavior.BehaviorProblem;
import org.xast.kebab.behavior.DrawMode;
import org.xast.kebab.behavior.Drawable;
import org.xast.kebab.behavior.PlainBehaviorProblem;
import org.xast.kebab.math.Aabb;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.model.AlphaMode;
import org.xast.kebab.model.GizmoShape;
import org.xast.kebab.model.Material;
import org.xast.kebab.model.Meshes;
import org.xast.kebab.model.TextureRef;
import org.xast.kebab.model.TextureSlot;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.utils.Maybe;
import org.xast.kebab.utils.Params;

public class DecalBehavior implements ArchetypeBehavior {

    private static final String SURFACE = "surface";
    private static final String WIDTH = "width";
    private static final String HEIGHT = "height";
    private static final String BLEND = "blend";
    private static final float LIFT = 0.003f;
    private static final float THICKNESS = 0.01f;

    @Override
    public List<Drawable> drawableObjects(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        return size(archetype)
            .map(size -> List.of(new Drawable(
                Meshes.QUAD,
                matrix(node, size),
                new Material(Color.WHITE, texture(archetype, context), alpha(archetype), true),
                DrawMode.SOLID
            )))
            .unwrapOr(List.of());
    }

    @Override
    public Maybe<GizmoShape> gizmoSelectionShape(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        return size(archetype).map(size -> new GizmoShape.GizmoBox(
            new Vec3(size.getX(), size.getY(), THICKNESS),
            new Vec3(0f, 0f, LIFT)
        ));
    }

    @Override
    public Maybe<Aabb> bounds(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        return size(archetype).map(size -> Meshes.QUAD.bounds().transformed(matrix(node, size)));
    }

    @Override
    public List<BehaviorProblem> validate(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        List<BehaviorProblem> problems = new ArrayList<>();
        if (texture(archetype, context) instanceof TextureSlot.Missing missing) {
            problems.add(new PlainBehaviorProblem("decal: " + missing.reason()));
        }
        if (size(archetype).isNone()) {
            problems.add(new PlainBehaviorProblem("decal: width and height must be positive"));
        }
        return problems;
    }

    private static Maybe<Vec3> size(ArchetypeInstance archetype) {
        Maybe<Float> width = Params.number(archetype, WIDTH).filter(Params::positive);
        Maybe<Float> height = Params.number(archetype, HEIGHT).filter(Params::positive);
        if (width.isNone() || height.isNone()) {
            return Maybe.none();
        }
        return Maybe.some(new Vec3(width.unwrap(), height.unwrap(), 1f));
    }

    private static TextureSlot texture(ArchetypeInstance archetype, BehaviorContext context) {
        String id = Params.text(archetype, SURFACE).unwrapOr("");
        if (id.isBlank()) {
            return new TextureSlot.Missing("no surface");
        }
        return context.surfaces()
            .get(id)
            .<TextureSlot>map(surface -> new TextureSlot.Ref(new TextureRef(surface.color())))
            .unwrapOr(new TextureSlot.Missing("unknown surface `" + id + "`"));
    }

    private static AlphaMode alpha(ArchetypeInstance archetype) {
        return Params.flag(archetype, BLEND).unwrapOr(false) ? AlphaMode.BLEND : AlphaMode.CUTOUT;
    }

    private static Mat4 matrix(SceneNode node, Vec3 size) {
        return node.worldMatrix()
            .mulLocal(Mat4.translation(new Vec3(0f, 0f, LIFT)))
            .mulLocal(Mat4.scaling(size));
    }
}
