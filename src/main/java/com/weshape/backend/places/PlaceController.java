package com.weshape.backend.places;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.exception.ValidationException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Address search and place names for the map (signed in, so the shared quota is not open to all). */
@RestController
@RequestMapping("/api/v1/places")
public class PlaceController {

    private final PlaceSearch places;

    public PlaceController(PlaceSearch places) {
        this.places = places;
    }

    @GetMapping("/search")
    public ObjectNode search(@RequestParam String q, @RequestParam(required = false) String lang,
                             @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lon) {
        String text = q.trim();
        if (text.length() < 2 || text.length() > 200) throw new ValidationException("q", "Type 2 to 200 characters");
        return places.search(text, language(lang), lat, lon);
    }

    @GetMapping("/reverse")
    public ObjectNode reverse(@RequestParam double lat, @RequestParam double lon, @RequestParam(required = false) String lang,
                              @RequestParam(defaultValue = "false") boolean settlement) {
        if (!(lat >= -90 && lat <= 90)) throw new ValidationException("lat", "Latitude must be between -90 and 90");
        if (!(lon >= -180 && lon <= 180)) throw new ValidationException("lon", "Longitude must be between -180 and 180");
        return places.reverse(lat, lon, language(lang), settlement);
    }

    @GetMapping("/country")
    public ObjectNode country(@RequestParam String name) {
        if (name.isBlank() || name.length() > 100) throw new ValidationException("name", "A country's name");
        return places.country(name.trim());
    }

    private static String language(String lang) {
        return lang != null && lang.matches("[a-z]{2}") ? lang : null;
    }

    @ExceptionHandler(PlaceSearch.PlacesUnavailableException.class)
    public ResponseEntity<Map<String, Object>> unavailable(PlaceSearch.PlacesUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("status", 503, "error", "Service Unavailable", "message", e.getMessage(),
                        "reason", e.reason()));
    }
}
