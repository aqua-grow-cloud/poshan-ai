package com.poshanai.catalogue;

/** How many values of an attribute a recipe may carry. A yes/no attribute has the fixed options Yes and No. */
public enum AttributeKind {
    SINGLE,
    MULTI,
    YES_NO;

    public boolean allowsSeveral() {
        return this == MULTI;
    }
}
