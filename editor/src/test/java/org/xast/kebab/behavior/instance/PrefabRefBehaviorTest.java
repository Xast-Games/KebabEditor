package org.xast.kebab.behavior.instance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.CONTEXT;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.instanceOf;
import static org.xast.kebab.behavior.instance.BehaviorTestSupport.nodeAt;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.archetype.definition.ArchetypeDefinition;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.behavior.BehaviorProblem;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;

class PrefabRefBehaviorTest {

    private final PrefabRefBehavior behavior = new PrefabRefBehavior();

    private List<String> sharing(SceneNode node, ArchetypeInstance prefab) {
        return behavior.validate(node, prefab, CONTEXT).stream()
            .map(BehaviorProblem::getMessage)
            .filter(message -> message.contains("share a node"))
            .toList();
    }

    @Test
    void customArchetypesMayShareTheNode() {
        SceneNode node = nodeAt(Vec3.zero(), 1f);
        ArchetypeInstance prefab = instanceOf(BuiltinArchetypes.PREFAB_REF);
        node.addArchetype(prefab);
        node.addArchetype(new ArchetypeInstance(new ArchetypeDefinition("door")));

        assertTrue(sharing(node, prefab).isEmpty());
    }

    @Test
    void builtinArchetypesMayNotShareTheNode() {
        SceneNode node = nodeAt(Vec3.zero(), 1f);
        ArchetypeInstance prefab = instanceOf(BuiltinArchetypes.PREFAB_REF);
        node.addArchetype(prefab);
        node.addArchetype(instanceOf(BuiltinArchetypes.MODEL_REF));
        node.addArchetype(new ArchetypeInstance(new ArchetypeDefinition("door")));

        List<String> problems = sharing(node, prefab);

        assertEquals(1, problems.size());
        assertTrue(problems.get(0).endsWith(": model_ref"), problems.get(0));
    }

    @Test
    void aGreyboxMayNotShareTheNode() {
        SceneNode node = nodeAt(Vec3.zero(), 1f);
        ArchetypeInstance prefab = instanceOf(BuiltinArchetypes.PREFAB_REF);
        node.addArchetype(prefab);
        new Greybox(GreyboxShape.BOX, Vec3.one()).writeTo(node);

        List<String> problems = sharing(node, prefab);

        assertEquals(1, problems.size());
        assertTrue(problems.get(0).contains("greybox"), problems.get(0));
    }
}
