package org.xast.kebab.ui.surface;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import org.xast.kebab.editor.Editor;
import org.xast.kebab.project.ProjectAssets;
import org.xast.kebab.surface.Surface;
import org.xast.kebab.surface.SurfaceLibrary;
import org.xast.kebab.ui.HintText;
import org.xast.kebab.ui.NumberSpinner;
import org.xast.kebab.ui.validation.Rules;
import org.xast.kebab.ui.validation.ValidationGroup;
import org.xast.kebab.utils.DialogKeys;
import org.xast.kebab.utils.ErrorDialogs;
import org.xast.kebab.utils.FileChooser;
import org.xast.kebab.utils.Fonts;
import org.xast.kebab.utils.Maybe;

public class SurfaceDialog extends JDialog {

    public interface Saver {
        void save(Surface surface) throws IOException;
    }

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_]+");
    private static final double DEFAULT_TILE = 2.0;

    private final Editor editor;
    private final Path root;
    private final boolean fixedId;
    private final Saver saver;
    private final JTextField idField = new JTextField(24);
    private final JTextField nameField = new JTextField(24);
    private final NumberSpinner tileWidth = new NumberSpinner(DEFAULT_TILE, 0.01, 1000, 0.1);
    private final NumberSpinner tileHeight = new NumberSpinner(DEFAULT_TILE, 0.01, 1000, 0.1);
    private final JTextField colorField = new JTextField(24);
    private final JTextField normalField = new JTextField(24);
    private final JTextField roughnessField = new JTextField(24);
    private final JTextField occlusionField = new JTextField(24);
    private final JTextField heightField = new JTextField(24);
    private final NumberSpinner depth = new NumberSpinner(Surface.DEFAULT_DEPTH, 0, 0.5, 0.005);
    private final JButton confirmButton;
    private final ValidationGroup validation = new ValidationGroup();
    private Path lastFolder;

    public static SurfaceDialog create(JDialog owner, Editor editor, Saver saver) {
        return new SurfaceDialog(owner, editor, "New surface", "Create", Maybe.none(), false, saver);
    }

    public static SurfaceDialog edit(JDialog owner, Editor editor, Surface surface, Saver saver) {
        return new SurfaceDialog(owner, editor, "Edit surface", "Save", Maybe.some(surface), true, saver);
    }

    public static SurfaceDialog duplicate(JDialog owner, Editor editor, Surface surface, Saver saver) {
        return new SurfaceDialog(owner, editor, "Duplicate surface", "Create", Maybe.some(surface), false, saver);
    }

    private SurfaceDialog(
        JDialog owner,
        Editor editor,
        String title,
        String confirmText,
        Maybe<Surface> source,
        boolean fixedId,
        Saver saver
    ) {
        super(owner, title, true);
        this.editor = editor;
        this.root = editor.projectAssets().expect("No project is open").root().toAbsolutePath().normalize();
        this.fixedId = fixedId;
        this.saver = saver;
        this.lastFolder = root;
        this.confirmButton = new JButton(confirmText);

        source.ifSome(this::show);
        if (source.isSome() && !fixedId) {
            idField.setText(source.unwrap().id() + "_copy");
        }
        idField.setEditable(!fixedId);

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());

        add(buildFields(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        validation.add(idField, Rules.all(Rules.notEmpty("Id"), this::checkId));
        validation.add(colorField, Rules.all(Rules.notEmpty("Color"), this::checkMap));
        validation.add(normalField, this::checkOptionalMap);
        validation.add(roughnessField, this::checkOptionalMap);
        validation.add(occlusionField, this::checkOptionalMap);
        validation.add(heightField, this::checkOptionalMap);
        validation.addListener(() -> confirmButton.setEnabled(validation.isValid()));
        confirmButton.setEnabled(validation.isValid());

        getRootPane().setDefaultButton(confirmButton);
        DialogKeys.closeOnEscape(this, this::close);
        setMinimumSize(new Dimension(520, 0));
        pack();
        setLocationRelativeTo(owner);
    }

    private void show(Surface surface) {
        idField.setText(surface.id());
        nameField.setText(surface.name());
        tileWidth.setNumber(surface.tileWidth());
        tileHeight.setNumber(surface.tileHeight());
        colorField.setText(relative(surface.color()));
        normalField.setText(surface.normal().mapOr("", this::relative));
        roughnessField.setText(surface.roughness().mapOr("", this::relative));
        occlusionField.setText(surface.occlusion().mapOr("", this::relative));
        heightField.setText(surface.height().mapOr("", this::relative));
        depth.setNumber(surface.depth());
        lastFolder = surface.color().getParent();
    }

    private String relative(Path path) {
        try {
            return SurfaceLibrary.relative(root, path);
        } catch (IOException e) {
            return path.toString();
        }
    }

    private JPanel buildFields() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(BorderFactory.createEmptyBorder(12, 16, 4, 16));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.weightx = 1.0;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(4, 0, 6, 0);

        JComponent[] rows = {
            labeledRow("Id",                        idField),
            labeledRow("Name",                      nameField),
            labeledRow("Tile, metres (across, up)", tileRow()),
            labeledRow("Color",                     mapRow(colorField, true)),
            labeledRow("Normal (OpenGL)",           mapRow(normalField, false)),
            labeledRow("Roughness",                 mapRow(roughnessField, false)),
            labeledRow("Ambient occlusion",         mapRow(occlusionField, false)),
            labeledRow("Height (white is high)",    mapRow(heightField, false)),
            labeledRow("Relief depth, metres",      depth),
            HintText.of("Textures must be inside the asset root, " + root + ". Only the color map is required.")
        };
        for (int i = 0; i < rows.length; i++) {
            constraints.gridy = i;
            content.add(rows[i], constraints);
        }
        return content;
    }

    private JPanel tileRow() {
        JPanel row = new JPanel(new GridLayout(1, 2, 8, 0));
        row.add(tileWidth);
        row.add(tileHeight);
        return row;
    }

    private JPanel mapRow(JTextField field, boolean suggestsName) {
        field.setFont(Fonts.ui());
        JButton browse = new JButton("…");
        browse.setFont(Fonts.ui());
        browse.addActionListener(e -> new FileChooser(FileChooser.FileChooserMode.FILES, "jpg", "jpeg", "png")
            .startIn(lastFolder)
            .open(this, file -> choose(field, file, suggestsName)));

        JPanel row = new JPanel(new BorderLayout(4, 0));
        row.add(field, BorderLayout.CENTER);
        row.add(browse, BorderLayout.EAST);
        return row;
    }

    private void choose(JTextField field, File file, boolean suggestsName) throws IOException {
        Path path = file.toPath().toAbsolutePath().normalize();
        String relative = SurfaceLibrary.relative(root, path);
        lastFolder = path.getParent();
        field.setText(relative);

        if (suggestsName && !fixedId && idField.getText().isBlank()) {
            String folder = lastFolder.equals(root) ? stem(path) : lastFolder.getFileName().toString();
            idField.setText(folder.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", ""));
            if (nameField.getText().isBlank()) {
                nameField.setText(folder);
            }
        }
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));

        JButton cancelButton = new JButton("Cancel");
        cancelButton.setFont(Fonts.ui());
        cancelButton.addActionListener(e -> close());

        confirmButton.setFont(Fonts.ui());
        confirmButton.addActionListener(e -> confirm());

        footer.add(cancelButton);
        footer.add(confirmButton);
        return footer;
    }

    private void confirm() {
        if (!validation.isValid()) {
            return;
        }
        validation.hidePopups();
        try {
            tileWidth.commitText();
            tileHeight.commitText();
            depth.commitText();
            String id = idField.getText().strip();
            String name = nameField.getText().strip();
            saver.save(new Surface(
                id,
                name.isEmpty() ? id : name,
                tileWidth.floatValue(),
                tileHeight.floatValue(),
                map(colorField).unwrap(),
                map(normalField),
                map(roughnessField),
                map(occlusionField),
                map(heightField),
                depth.floatValue()
            ));
            close();
        } catch (IOException e) {
            ErrorDialogs.show(this, "I/O error, cannot save the surface", e);
        } catch (IllegalArgumentException | ParseException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Cannot save the surface", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void close() {
        validation.hidePopups();
        dispose();
    }

    private Maybe<String> checkId(String text) {
        String id = text.strip();
        if (!ID.matcher(id).matches()) {
            return Maybe.some("Id may only contain A-Z, a-z, 0-9 and _");
        }
        if (!fixedId && editor.surfaces().contains(id)) {
            return Maybe.some("A surface with this id already exists");
        }
        return Maybe.none();
    }

    private Maybe<String> checkOptionalMap(String text) {
        return text.isBlank() ? Maybe.none() : checkMap(text);
    }

    private Maybe<String> checkMap(String text) {
        try {
            Path path = ProjectAssets.resolveInside(root, text.strip());
            return Files.isRegularFile(path) ? Maybe.none() : Maybe.some("No such file: " + text.strip());
        } catch (IOException e) {
            return Maybe.some(e.getMessage());
        }
    }

    private Maybe<Path> map(JTextField field) throws IOException {
        String text = field.getText().strip();
        return text.isEmpty() ? Maybe.none() : Maybe.some(ProjectAssets.resolveInside(root, text));
    }

    private static String stem(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static JPanel labeledRow(String label, JComponent field) {
        field.setFont(Fonts.ui());

        JPanel row = new JPanel(new BorderLayout(6, 4));
        JLabel text = new JLabel(label);
        text.setFont(Fonts.ui());
        row.add(text, BorderLayout.NORTH);
        row.add(field, BorderLayout.CENTER);
        return row;
    }
}
