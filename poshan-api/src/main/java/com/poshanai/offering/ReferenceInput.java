package com.poshanai.offering;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReferenceInput(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 200) String creator,
        @NotBlank @Size(max = 500) String link,
        @NotNull @Size(max = 1000) String description) {}
