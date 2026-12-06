package org.xast.kebab.surface;

import org.xast.kebab.utils.Maybe;

public record Trim(String surface, Maybe<String> walls, float top, float height) {}
