package org.xast.kebab.embed;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.io.IOException;
import java.nio.file.Path;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.JTextComponent;

import org.xast.kebab.archetype.builtin.BuiltinArchetypes;
import org.xast.kebab.editor.Editor;
import org.xast.kebab.logging.LogService;
import org.xast.kebab.math.Vec3;
import org.xast.kebab.playtest.PathRays;
import org.xast.kebab.playtest.PathThickness;
import org.xast.kebab.project.EditorSessions;
import org.xast.kebab.project.ProjectConfigStore;
import org.xast.kebab.scene.error.SceneException;
import org.xast.kebab.scene.error.SceneFormatException;
import org.xast.kebab.render.GizmoMode;
import org.xast.kebab.render.GizmoPivot;
import org.xast.kebab.scene.model.GreyboxShape;
import org.xast.kebab.scene.model.SceneNode;
import org.xast.kebab.ui.DeleteSelected;
import org.xast.kebab.ui.EditorView;
import org.xast.kebab.ui.SceneNavigator;
import org.xast.kebab.ui.archetype.ArchetypeManagerDialog;
import org.xast.kebab.ui.inspector.InspectorPane;
import org.xast.kebab.ui.navigation.FreeFlightNavigation;
import org.xast.kebab.ui.object.ObjectDialog;
import org.xast.kebab.ui.outliner.OutlinerPane;
import org.xast.kebab.ui.placement.SnapDistanceDialog;
import org.xast.kebab.ui.playtest.JumpLimitDialog;
import org.xast.kebab.ui.playtest.PlayerStartDialog;
import org.xast.kebab.ui.playtest.PlaytestController;
import org.xast.kebab.ui.project.AssetScopeDialog;
import org.xast.kebab.ui.project.NewSceneDialog;
import org.xast.kebab.utils.Maybe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jogamp.opengl.GLException;

/**
 * One scene open for editing inside a host: the viewport, and the Inspector and Outliner the host
 * places where it likes. Use it on the Swing thread.
 */
public final class KebabSession implements AutoCloseable {

    /** What a session asks of its host. */
    public interface Host {

        /** The scene now differs from the saved one, or matches it again. */
        void dirtyChanged(boolean dirty);

        /** Another scene should be opened, for example the one a prefab points at. */
        void openScene(Path scene);
    }

    private static final int INSPECTOR_MIN_WIDTH = 240;
    private static final float LIGHT_HEIGHT = 2f;
    // Gizmo drags change the scene every frame, so the comparison with the saved scene waits for a pause
    private static final int DIRTY_CHECK_MILLIS = 150;

    private final Editor editor;
    private final Host host;
    private final Maybe<EditorView> view;
    private final Maybe<PlaytestController> playtest;
    private final InspectorPane inspector;
    private final OutlinerPane outliner;
    private final SceneNavigator navigator;
    private final JComponent component;
    private final Timer dirtyCheck = new Timer(DIRTY_CHECK_MILLIS, e -> updateDirty());
    private final Runnable changed = dirtyCheck::restart;
    private boolean dirty;

    private KebabSession(Editor editor, Host host) {
        this.editor = editor;
        this.host = host;

        view = createView();
        inspector = new InspectorPane(editor);
        inspector.setMinimumSize(new Dimension(INSPECTOR_MIN_WIDTH, 0));
        component = viewport();
        playtest = view.map(viewport -> new PlaytestController(
            editor,
            viewport.getPlaytest(),
            (title, message) -> JOptionPane.showMessageDialog(component, message, title, JOptionPane.ERROR_MESSAGE),
            (starts, suggested) -> PlayerStartDialog.chooser(window()).choose(starts, suggested),
            LogService.get()
        ));

        navigator = new SceneNavigator(component, editor, host::openScene);
        outliner = new OutlinerPane(editor, nodes -> view.ifSome(viewport -> viewport.frame(nodes)), navigator);
        outliner.showSceneRoot();

        view.ifSome(viewport -> viewport.addNodeActivatedListener(this::editObject));

        dirtyCheck.setRepeats(false);
        editor.addSceneListener(changed);
        editor.addProjectListener(changed);
    }

    /** Whether the file is a scene registered in a kebab-project.json above it. */
    public static boolean isScene(Path file) {
        try {
            return ProjectConfigStore.isProjectFile(new ProjectConfigStore(new ObjectMapper()).scopeFor(file).projectFile());
        } catch (IOException e) {
            LogService.get().warn("Cannot read the project of " + file + ": " + e.getMessage());
            return false;
        }
    }

    /** A scene read from disk with its project, not shown yet. */
    public static final class Loaded {

        private final Editor editor;

        private Loaded(Editor editor) {
            this.editor = editor;
        }
    }

    /**
     * Reads a scene with the project that registers it, or as a project of its own.
     * Safe off the Swing thread; nothing is shown until {@link #open(Loaded, Host)}.
     */
    public static Loaded load(Path scene) throws SceneException, IOException {
        Editor editor = EditorSessions.create();
        editor.openProject(scene);
        return new Loaded(editor);
    }

    /** Shows a loaded scene. Call it on the Swing thread, after {@link Embedding#prepare()} has returned. */
    public static KebabSession open(Loaded loaded, Host host) {
        return new KebabSession(loaded.editor, host);
    }

    /** The 3D viewport. */
    public JComponent component() {
        return component;
    }

    public JComponent inspector() {
        return inspector;
    }

    public JComponent outliner() {
        return outliner;
    }

    public boolean isDirty() {
        return editor.hasUnsavedChanges();
    }

    public void save() throws SceneFormatException, IOException {
        editor.saveScene();
        updateDirty();
    }

    public void undo() {
        editor.undo();
    }

    public void redo() {
        editor.redo();
    }

    public void copy() {
        editor.copySelection();
    }

    public void cut() {
        if (editor.copySelection() > 0) {
            DeleteSelected.run(component, editor);
        }
    }

    public void paste() {
        editor.paste(view.map(EditorView::spawnPoint).unwrapOr(Vec3.zero()));
    }

    public void delete() {
        DeleteSelected.run(component, editor);
    }

    public void selectAll() {
        editor.selection().set(editor.sceneNodes());
    }

    /** Like Kebab's Ctrl+D, it leaves a focused text field alone. */
    public void duplicate() {
        if (!(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextComponent)) {
            editor.duplicateSelection();
        }
    }

    public void editSelected() {
        editor.selection().primary().ifSomeOrElse(this::editObject, () -> tell("Edit object", "Select an object first."));
    }

    public void openPrefab() {
        editor.selection().primary().ifSomeOrElse(
            navigator::openPrefab,
            () -> tell("Open prefab", "Select an object with a Prefab Reference first.")
        );
    }

    public void toggleSnapping() {
        editor.setSnapping(!editor.isSnapping());
    }

    public void togglePlacementRay() {
        view.ifSome(viewport -> {
            boolean on = !viewport.getPlacement().isActive();
            if (!on || isEditable()) {
                viewport.getPlacement().setActive(on);
            }
        });
    }

    /** Runs the level from a player start, or stops the run. */
    public void togglePlaytest() {
        playtest.ifSomeOrElse(
            PlaytestController::toggle,
            () -> tell("Run level", "The 3D viewport is unavailable, so the level cannot be run.")
        );
    }

    public boolean canPlaytest() {
        return playtest.isSome();
    }

    public boolean isPlaytesting() {
        return playtest.isSomeAnd(PlaytestController::isRunning);
    }

    public boolean arePathRaysShown() {
        return pathRays().isSomeAnd(PathRays::isVisible);
    }

    public void showPathRays(boolean shown) {
        pathRays().ifSome(rays -> rays.setVisible(shown));
    }

    /** The path being recorded cannot be cleared. */
    public boolean canClearPathRays() {
        return pathRays().isSomeAnd(rays -> !rays.isEmpty()) && !isPlaytesting();
    }

    public void clearPathRays() {
        playtest.ifSome(PlaytestController::clearPathRays);
    }

    public Maybe<PathThickness> pathThickness() {
        return pathRays().map(PathRays::thickness);
    }

    public void setPathThickness(PathThickness thickness) {
        pathRays().ifSome(rays -> rays.setThickness(thickness));
    }

    public boolean isReachabilityShown() {
        return playtest.isSomeAnd(controller -> controller.reachability().isEnabled());
    }

    public void showReachability(boolean shown) {
        playtest.ifSome(controller -> controller.reachability().setEnabled(shown));
    }

    /** None counts platforms however many jumps away they are. */
    public Maybe<Integer> jumpLimit() {
        return playtest.andThen(controller -> controller.reachability().jumpLimit());
    }

    public void setJumpLimit(Maybe<Integer> limit) {
        playtest.ifSome(controller -> controller.reachability().setJumpLimit(limit));
    }

    public void askJumpLimit() {
        JumpLimitDialog.ask(component, jumpLimit()).ifSome(limit -> setJumpLimit(Maybe.some(limit)));
    }

    public void addGreybox(GreyboxShape shape) {
        editing(() -> editor.spawnGreybox(shape, spawnPoint()));
    }

    public void addEmpty() {
        editing(() -> editor.spawnEmpty(spawnPoint()));
    }

    public void addPlayerStart() {
        editing(() -> editor.spawnArchetype(BuiltinArchetypes.PLAYER_START, spawnPoint()));
    }

    public void addPointLight() {
        addLight(BuiltinArchetypes.POINT_LIGHT);
    }

    public void addDirectionalLight() {
        addLight(BuiltinArchetypes.DIR_LIGHT);
    }

    public void addSpotLight() {
        addLight(BuiltinArchetypes.SPOT_LIGHT);
    }

    public void frameSelected() {
        view.ifSome(EditorView::frameSelection);
    }

    public Maybe<GizmoMode> gizmoMode() {
        return view.map(EditorView::getGizmoMode);
    }

    public void setGizmoMode(GizmoMode mode) {
        view.ifSome(viewport -> viewport.setGizmoMode(mode));
    }

    public Maybe<GizmoPivot> gizmoPivot() {
        return view.map(EditorView::getGizmoPivot);
    }

    public void setGizmoPivot(GizmoPivot pivot) {
        view.ifSome(viewport -> viewport.setGizmoPivot(pivot));
    }

    public boolean isPlacementRayOn() {
        return view.isSomeAnd(viewport -> viewport.getPlacement().isActive());
    }

    public Maybe<GreyboxShape> placementShape() {
        return view.map(viewport -> viewport.getPlacement().getShape());
    }

    public void setPlacementShape(GreyboxShape shape) {
        view.ifSome(viewport -> viewport.getPlacement().setShape(shape));
    }

    public boolean isSnapping() {
        return editor.isSnapping();
    }

    public void askSnapDistance() {
        if (isEditable()) {
            SnapDistanceDialog.ask(component, editor);
        }
    }

    public boolean areIconsShown() {
        return view.isSomeAnd(EditorView::isShowIcons);
    }

    public void showIcons(boolean shown) {
        view.ifSome(viewport -> viewport.setShowIcons(shown));
    }

    public boolean isNoVolumeRendered() {
        return view.isSomeAnd(EditorView::isRenderNoVolume);
    }

    public void renderNoVolume(boolean rendered) {
        view.ifSome(viewport -> viewport.setRenderNoVolume(rendered));
    }

    /** Creates a scene in this scene's project and asks the host to open it next to this one. */
    public void newScene() {
        new NewSceneDialog(window(), editor, false, (folder, name) -> host.openScene(editor.createSceneFile(folder, name)))
            .setVisible(true);
    }

    public void manageArchetypes() {
        new ArchetypeManagerDialog(window(), editor).setVisible(true);
    }

    public void editAssetFolders() {
        new AssetScopeDialog(window(), editor).setVisible(true);
    }

    @Override
    public void close() {
        playtest.ifSome(PlaytestController::stop);
        dirtyCheck.stop();
        editor.removeSceneListener(changed);
        editor.removeProjectListener(changed);
        inspector.close();
        outliner.close();
        view.ifSome(EditorView::close);
    }

    private Maybe<PathRays> pathRays() {
        return playtest.map(PlaytestController::pathRays);
    }

    private Vec3 spawnPoint() {
        return view.map(EditorView::spawnPoint).unwrapOr(Vec3.zero());
    }

    private void addLight(String archetypeId) {
        editing(() -> editor.spawnArchetype(archetypeId, spawnPoint().add(new Vec3(0, LIGHT_HEIGHT, 0))));
    }

    // A playtest plays the scene as it was when it started, so edits wait until it stops
    private boolean isEditable() {
        if (editor.isPlaytesting()) {
            tell("Playtest running", "The level is being playtested. Stop the playtest (Esc) to edit it.");
            return false;
        }
        return true;
    }

    private void editing(Runnable action) {
        if (isEditable()) {
            action.run();
        }
    }

    private Window window() {
        return SwingUtilities.getWindowAncestor(component);
    }

    private void editObject(SceneNode node) {
        new ObjectDialog(SwingUtilities.getWindowAncestor(component), editor, node).setVisible(true);
    }

    private void tell(String title, String message) {
        JOptionPane.showMessageDialog(component, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    private Maybe<EditorView> createView() {
        try {
            EditorView viewport = new EditorView(editor);
            viewport.setNavigationMode(new FreeFlightNavigation());
            return Maybe.some(viewport);
        } catch (GLException e) {
            LogService.get().error("OpenGL 3.x is not available, the 3D viewport is disabled", e);
            return Maybe.none();
        }
    }

    private JComponent viewport() {
        if (view.isSome()) {
            return view.unwrap();
        }
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JLabel("3D viewport unavailable: OpenGL 3.x is not supported", SwingConstants.CENTER), BorderLayout.CENTER);
        return panel;
    }

    private void updateDirty() {
        boolean now = editor.hasUnsavedChanges();
        if (now != dirty) {
            dirty = now;
            host.dirtyChanged(now);
        }
    }
}
