package com.poshanai.catalogue;

import java.util.UUID;

/** One option of an attribute as the operator submits it: an existing option keeps its id, a new one has none. */
public record AttributeOptionInput(UUID id, String label) {}
