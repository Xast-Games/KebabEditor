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
import org.xast.kebab.math.Vec3;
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
import org.xast.kebab.surface.Trim;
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
            Looks looks = looks(greybox, node.worldMatrix(), rooms, library);
            looks.faces().forEach((surface, faces) -> solids.add(new Drawable(
                greybox.shape() == GreyboxShape.BOX ? Meshes.cubeFaces(faces) : solidMesh(greybox.shape()),
                world,
                surface.andThen(library::get).mapOrElse(() -> material(greybox), GreyboxRenderer::material),
                DrawMode.SOLID
            )));
            looks.bands().forEach(band -> solids.add(new Drawable(
                Meshes.sideBand(band.band()),
                world,
                band.surface().andThen(library::get).mapOrElse(() -> material(greybox), surface -> bandMaterial(band, surface)),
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
            surface.tileHeight(),
            false
        );
    }

    record Band(Maybe<String> surface, BandFit fit, Meshes.SideBand band) {}

    enum BandFit {
        WORLD,
        ANCHORED,
        STRETCHED
    }

    static Material bandMaterial(Band band, Surface surface) {
        return switch (band.fit()) {
            case WORLD -> material(surface);
            case ANCHORED -> material(surface).withTile(surface.tileWidth(), 0f);
            case STRETCHED -> material(surface).withTile(surface.tileWidth(), 0f).withClampedRows();
        };
    }

    record Looks(Map<Maybe<String>, Integer> faces, List<Band> bands) {}

    static Looks looks(Greybox greybox, Mat4 nodeWorld, List<Room> rooms, SurfaceLibrary library) {
        Map<Maybe<String>, Integer> faces = new LinkedHashMap<>();
        List<Band> bands = new ArrayList<>();
        if (greybox.shape() == GreyboxShape.SPHERE) {
            faces.put(greybox.surface().filter(library::contains), Meshes.ALL_CUBE_FACES);
            return new Looks(faces, bands);
        }
        Mat4 unit = nodeWorld.mul(Mat4.scaling(greybox.size()));
        for (GreyboxFace face : GreyboxFace.values()) {
            Maybe<String> surface = SurfaceRules.faceSurface(greybox, face, nodeWorld, rooms, library);
            List<Band> split = SurfaceRules.faceTrim(greybox, face, nodeWorld, rooms, library)
                .mapOr(List.of(), trim -> trimmedFace(face, unit, trim, surface, library));
            if (split.isEmpty()) {
                faces.merge(surface, 1 << face.ordinal(), (a, b) -> a | b);
            } else {
                bands.addAll(split);
            }
        }
        return new Looks(faces, bands);
    }

    static List<Band> trimmedFace(GreyboxFace face, Mat4 unit, Trim trim, Maybe<String> fallback, SurfaceLibrary library) {
        Vec3 onFace = face.normal().mul(0.5f);
        float base = unit.transformPoint(onFace).getY();
        float rise = unit.transformPoint(onFace.add(Vec3.unitY())).getY() - base;
        if (rise <= 1e-6f) {
            return List.of();
        }
        float splitAt = trim.top() - trim.height();
        float split = (splitAt - base) / rise;
        if (split >= 0.5f) {
            return List.of();
        }

        List<Band> bands = new ArrayList<>();
        if (split > -0.5f) {
            Maybe<Surface> walls = trim.walls().andThen(library::get);
            float vBottom = walls.mapOr(0f, surface -> (splitAt - (base - 0.5f * rise)) / surface.tileHeight());
            bands.add(new Band(
                walls.isSome() ? trim.walls() : fallback,
                walls.isSome() ? BandFit.ANCHORED : BandFit.WORLD,
                new Meshes.SideBand(face.ordinal(), -0.5f, split, vBottom, 0f)
            ));
        }

        float bottom = Math.max(split, -0.5f);
        bands.add(new Band(
            Maybe.some(trim.surface()),
            BandFit.STRETCHED,
            new Meshes.SideBand(
                face.ordinal(),
                bottom,
                0.5f,
                (trim.top() - (base + bottom * rise)) / trim.height(),
                (trim.top() - (base + 0.5f * rise)) / trim.height()
            )
        ));
        return bands;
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
