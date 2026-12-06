package com.poshanai.catalogue.api;

import com.poshanai.catalogue.CategoryService;
import com.poshanai.catalogue.CategoryView;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The category tree for everyone who is signed in, counting published recipes. */
@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    List<CategoryView> categories() {
        return categoryService.browse();
    }
}
