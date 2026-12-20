package org.xast.kebab.ui.placement;

import java.awt.Component;

import javax.swing.JOptionPane;

import org.xast.kebab.editor.Editor;

/** Asks for the grid step, which lives on the scene's snap_distance object, so it is saved with the level. */
public final class SnapDistanceDialog {

    private SnapDistanceDialog() {}

    public static void ask(Component parent, Editor editor) {
        Object input = JOptionPane.showInputDialog(
            parent,
            "Grid step in meters, stored on the level's Snap Distance object:",
            "Snap distance",
            JOptionPane.QUESTION_MESSAGE,
            null,
            null,
            String.valueOf(editor.snapDistance())
        );
        if (input == null) {
            return;
        }

        try {
            editor.setSnapDistance(Float.parseFloat(input.toString().trim().replace(',', '.')));
        } catch (IllegalArgumentException e) {
            // NumberFormatException included: keep the old value and say why.
            JOptionPane.showMessageDialog(
                parent,
                "'" + input + "' is not a positive number; the snap distance is unchanged.",
                "Invalid snap distance",
                JOptionPane.WARNING_MESSAGE
            );
        }
    }
}
