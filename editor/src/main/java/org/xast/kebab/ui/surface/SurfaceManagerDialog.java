package org.xast.kebab.ui.surface;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

import org.xast.kebab.editor.Editor;
import org.xast.kebab.surface.Surface;
import org.xast.kebab.surface.SurfaceLibrary;
import org.xast.kebab.surface.SurfaceRules;
import org.xast.kebab.utils.DialogKeys;
import org.xast.kebab.utils.ErrorDialogs;
import org.xast.kebab.utils.Fonts;

public class SurfaceManagerDialog extends JDialog {

    private final Editor editor;
    private final DefaultListModel<Surface> model = new DefaultListModel<>();
    private final JList<Surface> surfaceList = new JList<>(model);
    private final JButton editButton = new JButton("Edit");
    private final JButton duplicateButton = new JButton("Duplicate as...");
    private final JButton deleteButton = new JButton("Delete");

    public SurfaceManagerDialog(JFrame owner, Editor editor) {
        super(owner, "Manage surfaces", true);
        this.editor = editor;

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());
        setMinimumSize(new Dimension(640, 480));

        add(buildCenter(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);
        reload();

        pack();
        DialogKeys.closeOnEscape(this);
        setLocationRelativeTo(owner);
    }

    private JComponent buildCenter() {
        surfaceList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        surfaceList.setFont(Fonts.ui());
        surfaceList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                JList<?> list, Object value, int index,
                boolean selected, boolean focus
            ) {
                Surface surface = (Surface) value;
                return super.getListCellRendererComponent(
                    list,
                    surface.name() + "  (" + surface.id() + ")",
                    index, selected, focus
                );
            }
        });
        surfaceList.addListSelectionListener(e -> updateButtons());
        surfaceList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && surfaceList.getSelectedValue() != null) {
                    editSelected();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(surfaceList);
        scroll.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        return scroll;
    }

    private JPanel buildFooter() {
        JButton reloadButton = new JButton("Reload from file");
        reloadButton.setFont(Fonts.ui());
        reloadButton.setToolTipText("Reads " + SurfaceLibrary.FILE + " again after editing it by hand");
        reloadButton.addActionListener(e -> {
            editor.reloadSurfaces();
            reload();
        });

        JButton createButton = new JButton("Create");
        createButton.setFont(Fonts.ui());
        createButton.addActionListener(e -> SurfaceDialog.create(this, editor, this::added).setVisible(true));

        editButton.setFont(Fonts.ui());
        editButton.addActionListener(e -> editSelected());

        duplicateButton.setFont(Fonts.ui());
        duplicateButton.addActionListener(e ->
            SurfaceDialog.duplicate(this, editor, surfaceList.getSelectedValue(), this::added).setVisible(true)
        );

        deleteButton.setFont(Fonts.ui());
        deleteButton.addActionListener(e -> deleteSelected());

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        left.add(reloadButton);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        right.add(createButton);
        right.add(editButton);
        right.add(duplicateButton);
        right.add(deleteButton);

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(left, BorderLayout.WEST);
        footer.add(right, BorderLayout.EAST);
        return footer;
    }

    private void added(Surface surface) throws IOException {
        editor.addSurface(surface);
        reload();
        select(surface.id());
    }

    private void edited(Surface surface) throws IOException {
        editor.replaceSurface(surface);
        reload();
        select(surface.id());
    }

    private void editSelected() {
        SurfaceDialog.edit(this, editor, surfaceList.getSelectedValue(), this::edited).setVisible(true);
    }

    private void deleteSelected() {
        Surface surface = surfaceList.getSelectedValue();
        int uses = SurfaceRules.uses(editor.sceneNodes(), surface.id());
        String message = uses == 0
            ? "Delete '" + surface.name() + "'?"
            : "'" + surface.name() + "' is used " + uses + " time(s) in the open scene.\n"
                + "Those faces fall back to their room, box surface or prototype texture.";
        int answer = JOptionPane.showConfirmDialog(
            this,
            message + "\nThe texture files stay on disk.",
            "Delete surface",
            JOptionPane.OK_CANCEL_OPTION,
            uses == 0 ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE
        );
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            editor.removeSurface(surface.id());
            reload();
        } catch (IOException e) {
            ErrorDialogs.show(this, "Cannot save " + SurfaceLibrary.FILE, e);
        }
    }

    private void reload() {
        SurfaceLibrary library = editor.surfaces();
        model.clear();
        for (String id : library.ids()) {
            library.get(id).ifSome(model::addElement);
        }
        updateButtons();
    }

    private void select(String id) {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).id().equals(id)) {
                surfaceList.setSelectedIndex(i);
                surfaceList.ensureIndexIsVisible(i);
                return;
            }
        }
    }

    private void updateButtons() {
        boolean selected = surfaceList.getSelectedValue() != null;
        editButton.setEnabled(selected);
        duplicateButton.setEnabled(selected);
        deleteButton.setEnabled(selected);
    }
}
