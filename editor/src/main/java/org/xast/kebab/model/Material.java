package org.xast.kebab.model;

import java.awt.Color;
import java.util.Objects;

public record Material(
    Color baseColor,
    TextureSlot baseTexture,
    AlphaMode alpha,
    boolean doubleSided,
    float tileWidth,
    float tileHeight,
    boolean clampRows
) {

    public static final Material DEFAULT = solid(new Color(180, 180, 185));

    public Material {
        Objects.requireNonNull(baseColor, "baseColor");
        Objects.requireNonNull(baseTexture, "baseTexture");
        Objects.requireNonNull(alpha, "alpha");
        if (!(tileWidth > 0) || !(tileHeight >= 0)) {
            throw new IllegalArgumentException("tile must be positive, got " + tileWidth + " x " + tileHeight);
        }
    }

    public Material(Color baseColor, TextureSlot baseTexture, AlphaMode alpha, boolean doubleSided) {
        this(baseColor, baseTexture, alpha, doubleSided, 1f, 1f, false);
    }

    public static Material solid(Color color) {
        AlphaMode alpha = color.getAlpha() < 255 ? AlphaMode.BLEND : AlphaMode.OPAQUE;

        return new Material(color, TextureSlot.NONE, alpha, false);
    }

    public Material withBaseColor(Color color) {
        return new Material(color, baseTexture, alpha, doubleSided, tileWidth, tileHeight, clampRows);
    }

    public Material withTile(float width, float height) {
        return new Material(baseColor, baseTexture, alpha, doubleSided, width, height, clampRows);
    }

    public Material withClampedRows() {
        return new Material(baseColor, baseTexture, alpha, doubleSided, tileWidth, tileHeight, true);
    }
}
