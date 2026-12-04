package org.xast.kebab.scene.model;

import org.xast.kebab.math.Vec3;
import org.xast.kebab.utils.Maybe;

public enum GreyboxFace {
    RIGHT("+x", "Right", 1, 0, 0),
    LEFT("-x", "Left", -1, 0, 0),
    TOP("+y", "Top", 0, 1, 0),
    BOTTOM("-y", "Bottom", 0, -1, 0),
    FRONT("+z", "Front", 0, 0, 1),
    BACK("-z", "Back", 0, 0, -1);

    private final String jsonName;
    private final String displayName;
    private final float x;
    private final float y;
    private final float z;

    GreyboxFace(String jsonName, String displayName, float x, float y, float z) {
        this.jsonName = jsonName;
        this.displayName = displayName;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public String jsonName() {
        return jsonName;
    }

    public String displayName() {
        return displayName;
    }

    public Vec3 normal() {
        return new Vec3(x, y, z);
    }

    public static Maybe<GreyboxFace> fromJson(String value) {
        for (GreyboxFace face : values()) {
            if (face.jsonName.equals(value)) {
                return Maybe.some(face);
            }
        }
        return Maybe.none();
    }
}
