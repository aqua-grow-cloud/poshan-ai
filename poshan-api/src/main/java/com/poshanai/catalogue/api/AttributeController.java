package com.poshanai.catalogue.api;

import com.poshanai.catalogue.AttributeClassView;
import com.poshanai.catalogue.AttributeService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The attribute classes for everyone who is signed in, so recipe values can be read and filtered. */
@RestController
@RequestMapping("/api/v1/attribute-classes")
@RequiredArgsConstructor
class AttributeController {

    private final AttributeService attributeService;

    @GetMapping
    List<AttributeClassView> attributeClasses() {
        return attributeService.browse();
    }
}
