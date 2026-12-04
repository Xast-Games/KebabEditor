package org.xast.kebab.render;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.behavior.DrawMode;
import org.xast.kebab.behavior.Drawable;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.model.AlphaMode;
import org.xast.kebab.model.Material;
import org.xast.kebab.model.MeshData;
import org.xast.kebab.model.Meshes;
import org.xast.kebab.model.TextureRef;
import org.xast.kebab.model.TextureSlot;
import org.xast.kebab.scene.model.Greybox;
import org.xast.kebab.scene.model.GreyboxFace;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.surface.Room;
import org.xast.kebab.surface.Surface;
import org.xast.kebab.surface.SurfaceLibrary;
import org.xast.kebab.surface.SurfaceRules;
import org.xast.kebab.utils.Maybe;

import com.jogamp.opengl.GL3;

import lombok.RequiredArgsConstructor;

/**
 * Draws greyboxes as solid shapes covered with their prototype texture, with darker edges. A greybox with the no_volume
 * archetype has no solid; its edges show only while selected or while
 * {@code renderNoVolume} says so.
 */
@RequiredArgsConstructor
public class GreyboxRenderer implements RenderPass {

    private final DrawableRenderer drawableObjects;
    private final BooleanSupplier renderNoVolume;

    @Override
    public void render(GL3 gl, RenderContext context) {
        if (context.scene().isNone()) {
            return;
        }

        List<Drawable> solids = new ArrayList<>();
        List<Drawable> edges = new ArrayList<>();
        boolean wireframes = renderNoVolume.getAsBoolean();
        List<Room> rooms = SurfaceRules.rooms(context.scene().unwrap());

        context.scene().unwrap().traverse().forEach(node ->
            Greybox.of(node).ifSome(greybox -> collect(context, node, greybox, rooms, wireframes, solids, edges))
        );

        drawableObjects.draw(gl, context, solids, true);
        drawableObjects.draw(gl, context, edges, false);
    }

    private static void collect(
        RenderContext context,
        SceneNode node,
        Greybox greybox,
        List<Room> rooms,
        boolean wireframes,
        List<Drawable> solids,
        List<Drawable> edges
    ) {
        Mat4 world = node.worldMatrix().mul(Mat4.scaling(greybox.size()));
        boolean selected = context.isSelected(node);
        boolean noVolume = node.hasArchetype(BuiltinArchetypes.NO_VOLUME);

        if (noVolume && !wireframes && !selected) {
            return;
        }
        Color swatch = greybox.color().swatch();
        if (!noVolume) {
            SurfaceLibrary library = context.surfaces();
            looks(greybox, node.worldMatrix(), rooms, library).forEach((surface, faces) -> solids.add(new Drawable(
                greybox.shape() == GreyboxShape.BOX ? Meshes.cubeFaces(faces) : solidMesh(greybox.shape()),
                world,
                surface.andThen(library::get).mapOrElse(() -> material(greybox), GreyboxRenderer::material),
                DrawMode.SOLID
            )));
        }
        edges.add(new Drawable(
            edgeMesh(greybox.shape()),
            world,
            // The greybox's own color is the most visible line color when there is no solid behind it.
            Material.solid(selected ? Palette.SELECTION : noVolume ? swatch : edgeColor(swatch)),
            selected ? DrawMode.OVERLAY : DrawMode.SOLID
        ));
    }

    @Override
    public void dispose(GL3 gl) {
        // GPU meshes are owned by the shared DrawableRenderer.
    }

    @Override
    public void init(GL3 gl) {
        // Uses the shared DrawableRenderer, which the viewport initializes.
    }

    // White, so the texture shows its own colours; the shader maps it in world units
    static Material material(Greybox greybox) {
        return new Material(Color.WHITE, new TextureSlot.Resource(greybox.textureResource()), AlphaMode.OPAQUE, false);
    }

    static Material material(Surface surface) {
        return new Material(
            Color.WHITE,
            new TextureSlot.Ref(new TextureRef(surface.color())),
            AlphaMode.OPAQUE,
            false,
            surface.tileWidth(),
            surface.tileHeight()
        );
    }

    static Map<Maybe<String>, Integer> looks(Greybox greybox, Mat4 nodeWorld, List<Room> rooms, SurfaceLibrary library) {
        Map<Maybe<String>, Integer> looks = new LinkedHashMap<>();
        if (greybox.shape() == GreyboxShape.SPHERE) {
            looks.put(greybox.surface().filter(library::contains), Meshes.ALL_CUBE_FACES);
            return looks;
        }
        for (GreyboxFace face : GreyboxFace.values()) {
            Maybe<String> surface = SurfaceRules.faceSurface(greybox, face, nodeWorld, rooms, library);
            looks.merge(surface, 1 << face.ordinal(), (a, b) -> a | b);
        }
        return looks;
    }

    static MeshData solidMesh(GreyboxShape shape) {
        return switch (shape) {
            case BOX -> Meshes.CUBE_TRIANGLES;
            case SPHERE -> Meshes.SPHERE_TRIANGLES;
        };
    }

    static MeshData edgeMesh(GreyboxShape shape) {
        return switch (shape) {
            case BOX -> Meshes.CUBE_LINES;
            case SPHERE -> Meshes.SPHERE_LINES;
        };
    }

    private static Color edgeColor(Color base) {
        return new Color(
            (int) (base.getRed() * 0.45f),
            (int) (base.getGreen() * 0.45f),
            (int) (base.getBlue() * 0.45f),
            base.getAlpha()
        );
    }
}
