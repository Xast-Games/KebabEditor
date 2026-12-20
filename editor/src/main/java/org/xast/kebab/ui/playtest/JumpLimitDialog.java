package org.xast.kebab.ui.playtest;

import java.awt.Component;
import java.util.List;

import javax.swing.JOptionPane;

import org.xast.kebab.utils.Maybe;

/** Asks how many jumps the reachability check may count. */
public final class JumpLimitDialog {

    /** Jump limits offered without typing one in. */
    public static final List<Integer> PRESETS = List.of(1, 2, 3, 4, 5);

    private JumpLimitDialog() {}

    /** None when cancelled or the input is not a jump count. */
    public static Maybe<Integer> ask(Component parent, Maybe<Integer> current) {
        Object input = JOptionPane.showInputDialog(
            parent,
            "Only count platforms the actor gets to within this many jumps (a drop counts as one):",
            "Jump limit",
            JOptionPane.QUESTION_MESSAGE,
            null,
            null,
            String.valueOf(current.unwrapOr(PRESETS.getLast() + 1))
        );
        if (input == null) {
            return Maybe.none();
        }

        try {
            int limit = Integer.parseInt(input.toString().trim());
            if (limit < 0) {
                throw new NumberFormatException();
            }
            return Maybe.some(limit);
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(
                parent,
                "'" + input + "' is not a whole number of jumps, 0 or more.",
                "Invalid jump limit",
                JOptionPane.WARNING_MESSAGE
            );
            return Maybe.none();
        }
    }

    public static String jumps(int count) {
        return count == 1 ? "1 jump" : count + " jumps";
    }
}
