package org.xast.kebab.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Point;
import java.awt.geom.Point2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.xast.kebab.behavior.BehaviorContext;
import org.xast.kebab.editor.Editor;
import org.xast.kebab.logging.LogService;
import org.xast.kebab.math.Mat4;
import org.xast.kebab.math.Ray;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.render.ArchetypeIconRenderer;
import org.xast.kebab.render.ArchetypeIcons;
import org.xast.kebab.render.ArchetypeRenderer;
import org.xast.kebab.render.Camera;
import org.xast.kebab.render.DrawableRenderer;
import org.xast.kebab.render.GizmoInteraction;
import org.xast.kebab.render.GizmoMode;
import org.xast.kebab.render.GizmoPivot;
import org.xast.kebab.render.GizmoRenderer;
import org.xast.kebab.render.GreyboxRenderer;
import org.xast.kebab.render.GridRenderer;
import org.xast.kebab.render.IconLayout;
import org.xast.kebab.render.NodeBounds;
import org.xast.kebab.render.PathRayRenderer;
import org.xast.kebab.render.PickHit;
import org.xast.kebab.render.Picker;
import org.xast.kebab.render.PlacementRenderer;
import org.xast.kebab.render.PlaytestRenderer;
import org.xast.kebab.render.ReachabilityRenderer;
import org.xast.kebab.render.RenderContext;
import org.xast.kebab.render.RenderPass;
import org.xast.kebab.scene.model.Scene;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.ui.navigation.NavigationMode;
import org.xast.kebab.ui.placement.PlacementTool;
import org.xast.kebab.utils.KebabStyle;
import org.xast.kebab.utils.Maybe;

import com.jogamp.opengl.GL3;
import com.jogamp.opengl.GLAutoDrawable;
import com.jogamp.opengl.GLCapabilities;
import com.jogamp.opengl.GLEventListener;
import com.jogamp.opengl.GLProfile;
import com.jogamp.opengl.awt.GLJPanel;

import lombok.AccessLevel;
import lombok.Getter;

/**
 * The 3D viewport. A lightweight {@link GLJPanel}, so Swing popups and split
 * panes draw over it correctly.
 *
 * Frames are driven by a Swing timer and rendered synchronously on the EDT,
 * which means navigation, scene edits and rendering never race each other.
 *
 * A left click (press and release without dragging) selects what is under the
 * cursor, or places an object while the {@link PlacementTool} is active.
 * Shift+click adds an object to the selection, or takes it out.
 * Pressing on a gizmo handle drags it instead; 1, 2 and 3 switch the gizmo
 * between move, rotate and scale, and F frames the selection.
 */
public class EditorView extends GLJPanel implements GLEventListener, GizmoInteraction.Viewport {

    private static final int FRAME_MILLIS = 16;
    private static final float[] CLEAR_COLOR = { 28 / 255f, 30 / 255f, 34 / 255f };
    private static final float SPAWN_DISTANCE = 8f;
    private static final float MAX_GROUND_DISTANCE = 60f;
    private static final int CLICK_SLOP_PIXELS = 4;
    private static final float MIN_FRAME_RADIUS = 0.5f;
    // Leaves some room around what is framed
    private static final float FRAME_MARGIN = 1.2f;
    private static final int NOTICE_MILLIS = 1500;
    private static final int NOTICE_MARGIN = 12;
    private static final int NOTICE_PADDING = 8;
    private static final Color NOTICE_BACKGROUND = new Color(0, 0, 0, 160);

    private final Editor editor;
    private final Camera camera = new Camera();
    private final DrawableRenderer drawableObjects = new DrawableRenderer();
    private final GizmoRenderer gizmo = new GizmoRenderer();
    private final ArchetypeIcons icons = new ArchetypeIcons();
    private volatile boolean showIcons = true;
    private volatile boolean renderNoVolume = true;
    private final GizmoInteraction gizmoInteraction;
    // No-volume greyboxes can be clicked only while they are drawn.
    private final Picker picker = new Picker(() -> renderNoVolume);
    private final PlacementTool placement;
    private final List<Runnable> gizmoModeListeners = new ArrayList<>();
    private final List<RenderPass> passes = new ArrayList<>();
    private final Set<RenderPass> failedPasses = new HashSet<>();
    private final Timer timer;

    @Getter
    private final ViewportPlaytest playtest = new ViewportPlaytest(this);

    @Getter(AccessLevel.PACKAGE)
    private NavigationMode navigationMode;
    private long lastTime;
    private boolean glReady;
    private Maybe<Point> pressedAt = Maybe.none();
    private Maybe<Point> gizmoPressedAt = Maybe.none();
    private final List<Consumer<SceneNode>> nodeActivatedListeners = new ArrayList<>();
    private volatile String notice;
    private final Timer noticeTimer = new Timer(NOTICE_MILLIS, e -> {
        notice = null;
        repaint();
    });

    public EditorView(Editor editor) {
        this(editor, true);
    }

    protected EditorView(Editor editor, boolean interactive) {
        super(capabilities());
        this.editor = editor;

        setPreferredSize(new Dimension(800, 600));
        setMinimumSize(new Dimension(100, 100));
        setFocusable(true);

        if (interactive) {
            // Order matters: opaque scene geometry, then the translucent grid and placement
            // ghost over it, then the gizmo, which clears depth to stay on top.
            passes.add(new GreyboxRenderer(drawableObjects, () -> renderNoVolume));
            passes.add(new ArchetypeRenderer(drawableObjects));
            passes.add(new PathRayRenderer(drawableObjects, playtest.pathRays()));
            passes.add(new ReachabilityRenderer(drawableObjects, playtest.reachabilityMarks()));
            passes.add(new PlaytestRenderer(drawableObjects, playtest::getSession, playtest.pathRays()));
            passes.add(new GridRenderer());
            // Icons would hide the level while playing it.
            passes.add(new ArchetypeIconRenderer(drawableObjects, icons, () -> showIcons && !isPlaytesting()));
            passes.add(new PlacementRenderer(drawableObjects));
            passes.add(gizmo);
        }

        placement = new PlacementTool(this, editor, picker);
        gizmoInteraction = new GizmoInteraction(gizmo, editor::snapStep);
        gizmoInteraction.setChangeListener(editor::sceneChanged);
        // Registered before any navigation mode, so these listeners see events first.
        if (interactive) {
            installInput();
            setTransferHandler(new ViewportDropTarget(this, editor));
        }

        addGLEventListener(this);

        lastTime = System.nanoTime();
        timer = new Timer(FRAME_MILLIS, e -> tick());
        noticeTimer.setRepeats(false);

    }

    protected void addPass(RenderPass pass) {
        passes.add(pass);
    }

    protected DrawableRenderer drawables() {
        return drawableObjects;
    }

    @Override public void addNotify() {
        super.addNotify();
        lastTime = System.nanoTime();
        timer.start();
    }

    @Override public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    /** Stop input and the render timer, then release this window's OpenGL resources. */
    public void close() {
        timer.stop();
        noticeTimer.stop();
        setNavigationMode(null);
        nodeActivatedListeners.clear();
        gizmoModeListeners.clear();
        destroy();
    }

    private static GLCapabilities capabilities() {
        GLCapabilities caps = new GLCapabilities(GLProfile.get(GLProfile.GL3));
        caps.setDepthBits(24);
        caps.setSampleBuffers(true);
        caps.setNumSamples(4);
        return caps;
    }

    public Camera getCamera() {
        return camera;
    }

    @Override
    public Camera camera() {
        return camera;
    }

    public PlacementTool getPlacement() {
        return placement;
    }

    /** The ray from the eye through a point of this component, in component pixels. */
    @Override
    public Ray rayAt(int x, int y) {
        float width = Math.max(getWidth(), 1);
        float height = Math.max(getHeight(), 1);
        return camera.ray(2f * x / width - 1f, 1f - 2f * y / height, width / height);
    }

    @Override
    public Maybe<Point2D.Float> project(Vec3 world) {
        float width = Math.max(getWidth(), 1);
        float height = Math.max(getHeight(), 1);
        Mat4 viewProjection = camera.projection(width / height).mul(camera.view());
        float[] m = viewProjection.toArray();

        float x = m[0] * world.getX() + m[4] * world.getY() + m[8] * world.getZ() + m[12];
        float y = m[1] * world.getX() + m[5] * world.getY() + m[9] * world.getZ() + m[13];
        float w = m[3] * world.getX() + m[7] * world.getY() + m[11] * world.getZ() + m[15];
        if (w <= 1e-5f) {
            return Maybe.none();
        }
        return Maybe.some(new Point2D.Float((x / w + 1f) / 2f * width, (1f - y / w) / 2f * height));
    }

    /** What archetype behaviors need to draw and pick: the project's model resolver and scene file. */
    public Maybe<BehaviorContext> behaviorContext() {
        return editor.modelResolver().andThen(models ->
            editor.prefabResolver().andThen(prefabs ->
                editor.currentSceneFile().map(file -> new BehaviorContext(models, prefabs, file))));
    }

    /**
     * Where a new object should go: the point on the ground the camera looks at,
     * or a point a short way ahead when the ground is out of sight. Snapped to
     * the grid while snapping is on.
     */
    public Vec3 spawnPoint() {
        Vec3 eye = camera.getPosition();
        Vec3 dir = camera.forward();
        float distance = SPAWN_DISTANCE;
        boolean onGround = false;

        if (Math.abs(dir.getY()) > 1e-4f) {
            float t = -eye.getY() / dir.getY();
            if (t > 0 && t < MAX_GROUND_DISTANCE) {
                distance = t;
                onGround = true;
            }
        }

        Vec3 point = eye.add(dir.mulLocal(distance));
        if (onGround) {
            point.setY(0f);
        }
        editor.snapStep().ifSome(step -> point.set(
            snap(point.getX(), step),
            snap(point.getY(), step),
            snap(point.getZ(), step)
        ));
        return point;
    }

    /**
     * Where something dropped at a pixel goes: on the surface or ground under it, else a
     * short way along the ray. Snapped to the grid while snapping is on.
     */
    public Vec3 dropPoint(int x, int y) {
        Ray ray = rayAt(x, y);
        Vec3 point = editor.scene()
            .andThen(scene -> picker.pick(scene, behaviorContext(), ray, true))
            .map(hit -> hit.point().copy())
            .unwrapOrElse(() -> ray.point(SPAWN_DISTANCE));
        editor.snapStep().ifSome(step -> point.set(
            snap(point.getX(), step),
            snap(point.getY(), step),
            snap(point.getZ(), step)
        ));
        return point;
    }

    private static float snap(float value, float step) {
        return Math.round(value / step) * step;
    }

    private void installInput() {
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                // Clicking the viewport makes the scene active, e.g. for undo and redo.
                requestFocusInWindow();
                pressedAt = Maybe.none();
                if (isPlaytesting() || !SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                // A press on a gizmo handle starts a drag, which the camera must not see.
                if (!placement.isActive()
                    && gizmoInteraction.press(EditorView.this, editor.selection().nodes(), e.getX(), e.getY())) {
                    editor.history().begin();
                    gizmoPressedAt = Maybe.some(e.getPoint());
                    e.consume();
                    return;
                }
                pressedAt = Maybe.some(e.getPoint());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (isPlaytesting()) {
                    return;
                }
                if (gizmoInteraction.release()) {
                    editor.history().commit(switch (getGizmoMode()) {
                        case TRANSLATE -> "move";
                        case ROTATE -> "rotate";
                        case SCALE -> "scale";
                    });
                    boolean doubleClick = e.getClickCount() >= 2
                        && gizmoPressedAt.isSomeAnd(p -> p.distance(e.getPoint()) <= CLICK_SLOP_PIXELS);
                    gizmoPressedAt = Maybe.none();
                    if (doubleClick) {
                        editor.selection().primary().ifSome(EditorView.this::activate);
                    }
                    e.consume();
                    return;
                }
                boolean click = pressedAt.isSomeAnd(p -> p.distance(e.getPoint()) <= CLICK_SLOP_PIXELS);
                pressedAt = Maybe.none();
                if (click && SwingUtilities.isLeftMouseButton(e)) {
                    clicked(e.getX(), e.getY(), e.getClickCount(), e.isShiftDown());
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                placement.cursorLeft();
            }
        });

        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (isPlaytesting()) {
                    return;
                }
                placement.cursorMoved(e.getX(), e.getY());
                placement.setSurfacesIgnored(e.isAltDown());
                if (!placement.isActive()) {
                    gizmoInteraction.hover(EditorView.this, editor.selection().nodes(), e.getX(), e.getY());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (isPlaytesting()) {
                    return;
                }
                if (gizmoInteraction.isDragging()) {
                    gizmoInteraction.drag(EditorView.this, e.getX(), e.getY());
                    e.consume();
                    return;
                }
                placement.cursorMoved(e.getX(), e.getY());
                placement.setSurfacesIgnored(e.isAltDown());
            }
        });

        // While placing, the wheel sets the ghost's distance instead of moving the camera.
        addMouseWheelListener(e -> {
            if (placement.isActive()) {
                placement.wheel(e.getPreciseWheelRotation());
                e.consume();
            }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (isPlaytesting()) {
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE && gizmoInteraction.isDragging()) {
                    cancelDrag();
                    e.consume();
                    return;
                }
                if (!e.isControlDown() && !e.isAltDown() && !gizmoInteraction.isDragging()) {
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_F -> frameSelection();
                        case KeyEvent.VK_1, KeyEvent.VK_NUMPAD1 -> setGizmoMode(GizmoMode.TRANSLATE);
                        case KeyEvent.VK_2, KeyEvent.VK_NUMPAD2 -> setGizmoMode(GizmoMode.ROTATE);
                        case KeyEvent.VK_3, KeyEvent.VK_NUMPAD3 -> setGizmoMode(GizmoMode.SCALE);
                        default -> { }
                    }
                }
                if (!placement.isActive()) {
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    placement.setActive(false);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ALT) {
                    placement.setSurfacesIgnored(true);
                    e.consume();
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                if (!isPlaytesting() && e.getKeyCode() == KeyEvent.VK_ALT) {
                    placement.setSurfacesIgnored(false);
                    if (placement.isActive()) {
                        e.consume();
                    }
                }
            }
        });
    }

    /** @param extend add the object to the selection, or take it out if it is already there */
    private void clicked(int x, int y, int clickCount, boolean extend) {
        if (placement.isActive()) {
            placement.place();
            return;
        }

        if (editor.scene().isNone()) {
            return;
        }

        Scene scene = editor.scene().unwrap();
        Maybe<SceneNode> node = iconAt(scene, x, y)
            .orElse(() -> picker.pick(scene, behaviorContext(), rayAt(x, y), false).andThen(PickHit::node));

        if (extend) {
            node.ifSome(this::toggleSelected);
            return;
        }

        node.ifSomeOrElse(hit -> {
            editor.selection().select(hit);
            if (clickCount >= 2) {
                activate(hit);
            }
        }, editor.selection()::clear);
    }

    // The newest object added becomes the primary one, which the gizmo and inspector follow.
    private void toggleSelected(SceneNode node) {
        List<SceneNode> selected = new ArrayList<>(editor.selection().nodes());
        if (!selected.remove(node)) {
            selected.add(node);
        }
        editor.selection().set(selected);
    }

    private Maybe<SceneNode> iconAt(Scene scene, int x, int y) {
        if (!showIcons) {
            return Maybe.none();
        }

        return IconLayout.hit(IconLayout.of(scene, camera, getWidth(), getHeight(), icons), x, y)
            .map(IconLayout.Placement::node);
    }

    /** Jumps the camera to the selected objects, keeping its direction. */
    public void frameSelection() {
        frame(editor.selection().nodes());
    }

    /** Jumps the camera so the nodes and their children fill the view, keeping its direction. */
    public void frame(List<SceneNode> nodes) {
        if (isPlaytesting()) {
            return;
        }
        NodeBounds.of(nodes, behaviorContext()).ifSome(box -> {
            Vec3 min = new Vec3(box.getMinX(), box.getMinY(), box.getMinZ());
            Vec3 max = new Vec3(box.getMaxX(), box.getMaxY(), box.getMaxZ());
            float radius = Math.max(max.distance(min) / 2, MIN_FRAME_RADIUS);
            float aspect = Math.max(getWidth(), 1) / (float) Math.max(getHeight(), 1);
            camera.frame(min.lerp(max, 0.5f), radius * FRAME_MARGIN, aspect);
        });
    }

    /** Shows a short message over the viewport for a moment, e.g. the new fly speed. */
    public void showNotice(String text) {
        notice = text;
        noticeTimer.restart();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        String text = notice;
        if (text == null) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(KebabStyle.getCurrent().uiFont());
            FontMetrics metrics = g2.getFontMetrics();
            int width = metrics.stringWidth(text) + 2 * NOTICE_PADDING;
            int height = metrics.getHeight() + NOTICE_PADDING;
            int x = NOTICE_MARGIN;
            int y = getHeight() - NOTICE_MARGIN - height;
            g2.setColor(NOTICE_BACKGROUND);
            g2.fillRoundRect(x, y, width, height, 8, 8);
            g2.setColor(Color.WHITE);
            g2.drawString(text, x + NOTICE_PADDING, y + NOTICE_PADDING / 2 + metrics.getAscent());
        } finally {
            g2.dispose();
        }
    }

    public boolean isShowIcons() {
        return showIcons;
    }

    public void setShowIcons(boolean showIcons) {
        this.showIcons = showIcons;
    }

    /** Whether greyboxes with the No Volume archetype are drawn as wireframes (and pickable) or hidden. */
    public boolean isRenderNoVolume() {
        return renderNoVolume;
    }

    public void setRenderNoVolume(boolean renderNoVolume) {
        this.renderNoVolume = renderNoVolume;
    }

    private void activate(SceneNode node) {
        SwingUtilities.invokeLater(() -> nodeActivatedListeners.forEach(listener -> listener.accept(node)));
    }

    public void addNodeActivatedListener(Consumer<SceneNode> listener) {
        nodeActivatedListeners.add(listener);
    }

    public GizmoMode getGizmoMode() {
        return gizmo.getMode();
    }

    public void setGizmoMode(GizmoMode mode) {
        if (gizmo.getMode() == mode) {
            return;
        }
        cancelDrag();
        gizmo.setMode(mode);
        gizmoModeListeners.forEach(Runnable::run);
    }

    public GizmoPivot getGizmoPivot() {
        return gizmo.getPivot();
    }

    /** Whether several selected objects rotate and scale each around its own origin or together around their center. */
    public void setGizmoPivot(GizmoPivot pivot) {
        if (gizmo.getPivot() == pivot) {
            return;
        }
        cancelDrag();
        gizmo.setPivot(pivot);
        gizmoModeListeners.forEach(Runnable::run);
    }

    private void cancelDrag() {
        gizmoInteraction.cancel();
        editor.history().cancel();
    }

    /** Called when the gizmo mode or pivot changes, e.g. to keep menu items in sync. */
    public void addGizmoModeListener(Runnable listener) {
        gizmoModeListeners.add(listener);
    }

    public void setNavigationMode(NavigationMode mode) {
        if (navigationMode != null) navigationMode.detach();
        navigationMode = mode;
        if (navigationMode != null) navigationMode.attach(this);
        requestFocusInWindow();
    }

    public boolean isPlaytesting() {
        return playtest.isRunning();
    }

    /** Drop any gizmo drag, placement or click in progress, e.g. when a playtest takes over. */
    void cancelEditingInput() {
        gizmoInteraction.cancel();
        placement.setActive(false);
        pressedAt = Maybe.none();
        gizmoPressedAt = Maybe.none();
    }

    private void tick() {
        long now = System.nanoTime();
        double dt = (now - lastTime) / 1e9;
        lastTime = now;

        if (navigationMode != null) navigationMode.update(dt);
        display();
    }

    @Override
    public void init(GLAutoDrawable drawable) {
        GL3 gl = drawable.getGL().getGL3();
        LogService.get().info("OpenGL " + gl.glGetString(GL3.GL_VERSION)
            + " on " + gl.glGetString(GL3.GL_RENDERER));

        gl.glEnable(GL3.GL_DEPTH_TEST);
        gl.glDepthFunc(GL3.GL_LEQUAL);
        gl.glEnable(GL3.GL_CULL_FACE);
        gl.glCullFace(GL3.GL_BACK);
        gl.glEnable(GL3.GL_MULTISAMPLE);

        failedPasses.clear();
        try {
            drawableObjects.init(gl);
        } catch (RuntimeException e) {
            LogService.get().error("Viewport: mesh shader failed to initialize", e);
        }
        for (RenderPass pass : passes) {
            try {
                pass.init(gl);
            } catch (RuntimeException e) {
                fail(pass, "initialize", e);
            }
        }

        glReady = true;
    }

    @Override
    public void display(GLAutoDrawable drawable) {
        if (!glReady) {
            return;
        }

        GL3 gl = drawable.getGL().getGL3();
        gl.glClearColor(CLEAR_COLOR[0], CLEAR_COLOR[1], CLEAR_COLOR[2], 1f);
        gl.glClear(GL3.GL_COLOR_BUFFER_BIT | GL3.GL_DEPTH_BUFFER_BIT);

        RenderContext context = RenderContext.of(
            camera,
            drawable.getSurfaceWidth(),
            drawable.getSurfaceHeight(),
            editor.scene(),
            editor.currentSceneFile(),
            behaviorContext(),
            // While playing, nothing is selected or being placed, so no gizmo or ghost shows.
            isPlaytesting() ? List.of() : editor.selection().nodes(),
            isPlaytesting() ? Maybe.none() : placement.preview(),
            editor.surfaces()
        );

        for (RenderPass pass : passes) {
            if (failedPasses.contains(pass)) {
                continue;
            }
            try {
                pass.render(gl, context);
            } catch (RuntimeException e) {
                fail(pass, "render", e);
            }
        }

        drawableObjects.endFrame(gl);
    }

    @Override
    public void reshape(GLAutoDrawable drawable, int x, int y, int width, int height) {
        // JOGL already updates glViewport; projection is rebuilt from the size every frame.
    }

    @Override
    public void dispose(GLAutoDrawable drawable) {
        GL3 gl = drawable.getGL().getGL3();
        glReady = false;

        for (RenderPass pass : passes.reversed()) {
            try {
                pass.dispose(gl);
            } catch (RuntimeException e) {
                LogService.get().error("Failed to dispose " + pass.getClass().getSimpleName(), e);
            }
        }
        drawableObjects.dispose(gl);
    }

    // A broken pass is disabled instead of logging the same error every frame.
    private void fail(RenderPass pass, String stage, RuntimeException e) {
        failedPasses.add(pass);
        LogService.get().error(
            "Viewport: " + pass.getClass().getSimpleName() + " failed to " + stage + " and was disabled",
            e
        );
    }
}
