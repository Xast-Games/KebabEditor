package org.xast.kebab.behavior.instance;

import java.util.ArrayList;
import java.util.List;

import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.archetype.instance.NodeArchetype;
import org.xast.kebab.behavior.ArchetypeBehavior;
import org.xast.kebab.behavior.BehaviorContext;
import org.xast.kebab.behavior.BehaviorProblem;
import org.xast.kebab.behavior.Drawable;
import org.xast.kebab.behavior.PlainBehaviorProblem;
import org.xast.kebab.math.Aabb;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.model.GizmoShape;
import org.xast.kebab.playtest.physics.PhysicsVolume;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.scene.resolve.PrefabResult.BrokenPrefab;
import org.xast.kebab.scene.resolve.PrefabResult.LoadedPrefab;
import org.xast.kebab.utils.Maybe;
import org.xast.kebab.utils.Params;

public class PrefabRefBehavior implements ArchetypeBehavior {

    private static final String PATH = "path";

    // What this node's path leads to once checked: 
    // a prefab we can draw (Open) 
    // or 
    // a reason we cannot (Blocked)
    private sealed interface Target {

        // The loaded prefab plus the context to draw its contents in
        record Open(LoadedPrefab prefab, BehaviorContext context) implements Target {}

        // Nothing is drawn from the prefab: 
        // the file is missing or unreadable, it contains itself, or nesting is too deep
        record Blocked(String detail) implements Target {}
    }

    @Override
    public List<Drawable> drawableObjects(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        Mat4 world = node.worldMatrix();

        return switch (target(archetype, context)) {
            case Target.Open open -> innerDrawableObjects(open, world);
            case Target.Blocked blocked -> List.of(Placeholders.brokenCube(world, blocked.detail()));
        };
    }

    @Override
    public Maybe<GizmoShape> gizmoSelectionShape(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        return Maybe.some(switch (target(archetype, context)) {
            case Target.Open open -> contentsBounds(open)
                .<GizmoShape>map(GizmoShape.GizmoAabb::new)
                .unwrapOr(new GizmoShape.GizmoBox(Vec3.one()));
            case Target.Blocked _ -> new GizmoShape.GizmoBox(Vec3.one());
        });
    }

    @Override
    public Maybe<Aabb> bounds(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        Mat4 world = node.worldMatrix();

        return Maybe.some(switch (target(archetype, context)) {
            case Target.Open open -> contentsBounds(open)
                .map(box -> box.transformed(world))
                .unwrapOr(Placeholders.brokenBounds(world));
            case Target.Blocked _ -> Placeholders.brokenBounds(world);
        });
    }

    @Override
    public List<BehaviorProblem> validate(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        List<BehaviorProblem> problems = new ArrayList<>();

        List<String> builtins = node.getArchetypes().stream()
            .map(NodeArchetype::archetypeId)
            .filter(id -> !id.equals(BuiltinArchetypes.PREFAB_REF))
            .filter(id -> BuiltinArchetypes.find(id).isSome())
            .toList();
        if (!builtins.isEmpty()) {
            problems.add(problem("prefab_ref: built-in archetypes cannot share a node with a prefab reference: " + String.join(", ", builtins)));
        }
        if (Greybox.of(node).isSome()) {
            problems.add(problem("prefab_ref: a greybox cannot share a node with a prefab reference"));
        }

        if (target(archetype, context) instanceof Target.Blocked blocked) {
            problems.add(problem("prefab_ref: " + blocked.detail()));
        }

        return problems;
    }

    private static Target target(ArchetypeInstance archetype, BehaviorContext context) {
        String path = Params.text(archetype, PATH).unwrapOr("");

        return switch (context.prefabs().resolve(context.scene(), path)) {
            case BrokenPrefab broken -> new Target.Blocked(broken.detail());

            case LoadedPrefab prefab -> {
                if (context.isActive(prefab.path())) {
                    yield new Target.Blocked("Prefab contains itself: " + prefab.path().getFileName());
                }
                if (context.isTooDeep()) {
                    yield new Target.Blocked("Prefabs are nested deeper than " + BehaviorContext.MAX_PREFAB_DEPTH);
                }

                yield new Target.Open(prefab, context.within(prefab.path()));
            }
        };
    }

    // Collides like it is drawn: the contents' archetypes, placed by the referencing node
    @Override
    public List<PhysicsVolume> physicsVolumes(
        SceneNode node,
        ArchetypeInstance archetype,
        BehaviorContext context
    ) {
        if (!(target(archetype, context) instanceof Target.Open open)) {
            return List.of();
        }

        Mat4 base = node.worldMatrix();
        List<PhysicsVolume> volumes = new ArrayList<>();

        forEachBehavior(open, (behavior, innerNode, instance) -> {
            for (PhysicsVolume volume : behavior.physicsVolumes(innerNode, instance, open.context())) {
                volumes.add(volume.placedIn(base, node.getName()));
            }
        });

        return volumes;
    }

    // The prefab's nodes are positioned relative to its own root, so the referencing node's world matrix goes in front
    private static List<Drawable> innerDrawableObjects(Target.Open open, Mat4 base) {
        List<Drawable> drawableObjects = new ArrayList<>();

        forEachBehavior(open, (behavior, node, instance) -> {
            for (Drawable drawable : behavior.drawableObjects(node, instance, open.context())) {
                drawableObjects.add(new Drawable(
                    drawable.mesh(),
                    base.mul(drawable.world()),
                    drawable.material(),
                    drawable.mode()
                ));
            }
        });

        return drawableObjects;
    }

    // Stays in the prefab's own space; 
    // the caller applies the referencing node's transform
    private static Maybe<Aabb> contentsBounds(Target.Open open) {
        Aabb[] union = new Aabb[1];

        forEachBehavior(open, (behavior, node, instance) ->
            behavior.bounds(node, instance, open.context()).ifSome(box ->
                union[0] = union[0] == null ? box : union[0].union(box)
            )
        );

        return Maybe.ofNullable(union[0]);
    }

    @FunctionalInterface
    private interface BehaviorVisitor {
        void visit(ArchetypeBehavior behavior, SceneNode node, ArchetypeInstance instance);
    }

    // Archetypes the user defined have no built-in behavior, so they are skipped
    private static void forEachBehavior(Target.Open open, BehaviorVisitor visitor) {
        for (SceneNode node : open.prefab().scene().traverse().toList()) {
            for (NodeArchetype archetype : node.getArchetypes()) {
                if (archetype instanceof ArchetypeInstance instance) {
                    BuiltinBehaviors
                        .behaviorOf(instance.archetypeId())
                        .ifSome(behavior -> visitor.visit(behavior, node, instance));
                }
            }
        }
    }

    private static BehaviorProblem problem(String message) {
        return new PlainBehaviorProblem(message);
    }
}
