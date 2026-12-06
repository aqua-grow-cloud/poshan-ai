package com.poshanai.catalogue;

import java.util.List;
import java.util.UUID;

/**
 * An attribute class: a named group of attributes that applies to recipes in some categories (and below them).
 *
 * @param categoryIds the categories the class is attached to
 */
public record AttributeClassView(UUID id, String name, List<UUID> categoryIds, List<AttributeView> attributes) {

    public record AttributeView(UUID id, String name, AttributeKind kind, List<OptionView> options) {}

    public record OptionView(UUID id, String label) {}
}
