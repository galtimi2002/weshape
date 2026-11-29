package com.weshape.backend.trees;

import com.weshape.backend.exception.ValidationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The trees mapped around a place, for the home assessment's shade question (signed in). */
@RestController
@RequestMapping("/api/v1/trees")
public class TreeController {

    private final TreeData trees;

    public TreeController(TreeData trees) {
        this.trees = trees;
    }

    @GetMapping("/near")
    public TreesNear near(@RequestParam double lat, @RequestParam double lon) {
        if (!(lat >= -90 && lat <= 90)) throw new ValidationException("lat", "Latitude must be between -90 and 90");
        if (!(lon >= -180 && lon <= 180)) throw new ValidationException("lon", "Longitude must be between -180 and 180");
        return trees.near(lat, lon);
    }
}
