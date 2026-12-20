package org.xast.kebab.ui;

import java.awt.Image;
import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.swing.Icon;
import javax.swing.ImageIcon;

import org.xast.kebab.archetype.ArchetypeIcon;
import org.xast.kebab.archetype.instance.ArchetypeInstance;
import org.xast.kebab.archetype.instance.NodeArchetype;
import org.xast.kebab.render.ArchetypeIcons;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.utils.Maybe;

import com.formdev.flatlaf.extras.FlatSVGIcon;

/** Icons for scene objects in lists: the first archetype's icon, else the greybox shape, else an empty object. */
public final class NodeIcons {

    private static final Map<String, Icon> BUNDLED = new HashMap<>();

    private NodeIcons() {}

    public static Icon of(SceneNode node, int size) {
        for (NodeArchetype archetype : node.getArchetypes()) {
            Icon icon = of(archetype, size);
            if (icon != null) {
                return icon;
            }
        }

        String resource = Greybox.of(node)
            .mapOr(ArchetypeIcons.EMPTY_OBJECT, greybox -> greybox.shape() == GreyboxShape.SPHERE
                ? "archetypes/sphere.svg"
                : "archetypes/cube.svg");
        return bundled(resource, size);
    }

    /** The archetype's own icon, or null when it has none or is unresolved. */
    public static Icon of(NodeArchetype archetype, int size) {
        if (!(archetype instanceof ArchetypeInstance instance)) {
            return null;
        }
        return instance.getDefinition()
            .getIcon()
            .andThen(icon -> Maybe.ofNullable(of(icon, size)))
            .unwrapOr(null);
    }

    private static Icon of(ArchetypeIcon icon, int size) {
        return switch (icon) {
            case ArchetypeIcon.Bundled bundled -> bundled(bundled.resource(), size);
            case ArchetypeIcon.Loaded loaded -> scaled(loaded, size);
            case ArchetypeIcon.Handle handle -> handle(handle, size);
        };
    }

    private static Icon bundled(String resource, int size) {
        return BUNDLED.computeIfAbsent(resource + "@" + size, key -> new FlatSVGIcon(resource, size, size));
    }

    private static Icon handle(ArchetypeIcon.Handle handle, int size) {
        if (handle.path().toLowerCase(Locale.ROOT).endsWith(".svg")) {
            return new FlatSVGIcon(new File(handle.path())).derive(size, size);
        }
        return handle.loaded()
            .map(loaded -> scaled(loaded, size))
            .unwrapOr(null);
    }

    private static Icon scaled(ArchetypeIcon.Loaded loaded, int size) {
        Image image = loaded.icon().getScaledInstance(size, size, Image.SCALE_SMOOTH);
        return new ImageIcon(image);
    }
}
