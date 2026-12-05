package org.xast.kebab.ui;

import javax.swing.BorderFactory;
import javax.swing.JTextArea;
import javax.swing.UIManager;

import org.xast.kebab.utils.Fonts;

public final class HintText {

    private HintText() {}

    public static JTextArea of(String text) {
        JTextArea hint = new JTextArea(text);
        hint.setEditable(false);
        hint.setFocusable(false);
        hint.setOpaque(false);
        hint.setColumns(36);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setBorder(BorderFactory.createEmptyBorder());
        hint.setFont(Fonts.ui().deriveFont(Fonts.ui().getSize2D() - 1f));
        hint.setForeground(UIManager.getColor("Label.disabledForeground"));
        return hint;
    }
}
