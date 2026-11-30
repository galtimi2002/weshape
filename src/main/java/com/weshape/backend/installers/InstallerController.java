package com.weshape.backend.installers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.exception.NotFoundException;
import com.weshape.backend.exception.ValidationException;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The installing companies page. The list needs a signed-in user; the logos are public pictures, so the app
 * can show them as plain images. Nothing about the user goes to the companies (Timi, 2026-11-30): the page
 * only shows their website and phone.
 */
@RestController
@RequestMapping("/api/v1/installers")
public class InstallerController {

    private final InstallerDirectory directory;
    private final ObjectMapper json;

    public InstallerController(InstallerDirectory directory, ObjectMapper json) {
        this.directory = directory;
        this.json = json;
    }

    /**
     * The companies in a country, optionally in one region and for some systems, alphabetical by name; and the
     * regions the country's companies name, for the region list.
     */
    @GetMapping
    public ObjectNode list(@RequestParam String country, @RequestParam(required = false) String region,
                           @RequestParam(required = false) List<String> system,
                           @RequestParam(required = false) String lang) {
        String c = country.trim().toUpperCase();
        if (!InstallerFile.COUNTRY.matcher(c).matches()) throw new ValidationException("country", "A two-letter country code");
        String r = region == null || region.isBlank() ? null : region.trim();
        if (r != null && r.length() > 80) throw new ValidationException("region", "At most 80 characters");
        String l = lang != null && InstallerFile.LANG.matcher(lang).matches() ? lang : null;
        Set<InstallerSystem> systems = EnumSet.noneOf(InstallerSystem.class);
        if (system != null) {
            for (String s : system) {
                try {
                    systems.add(InstallerSystem.valueOf(s.trim()));
                } catch (IllegalArgumentException e) {
                    throw new ValidationException("system", "Unknown system: " + s);
                }
            }
        }

        ObjectNode out = json.createObjectNode();
        out.put("country", c);
        ArrayNode regions = out.putArray("regions");
        directory.regions(c, l).forEach(regions::add);
        ArrayNode list = out.putArray("companies");
        for (Installer i : directory.find(c, r, systems, l)) {
            ObjectNode o = list.addObject();
            o.put("id", i.id());
            o.put("name", i.name());
            if (i.logo() != null) o.put("logo", "/api/v1/installers/logos/" + i.logo());
            ArrayNode rs = o.putArray("regions");
            i.in(c).regions().forEach(rs::add);
            ArrayNode ss = o.putArray("systems");
            i.systems().forEach(s -> ss.add(s.name()));
            if (i.website() != null) o.put("website", i.website());
            if (i.phone() != null) o.put("phone", i.phone());
            String about = i.about(l);
            if (about != null) o.put("about", about);
        }
        return out;
    }

    @GetMapping("/logos/{name}")
    public ResponseEntity<byte[]> logo(@PathVariable String name) {
        byte[] bytes = directory.logo(name);
        if (bytes == null) throw new NotFoundException("No such logo");
        MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG
                : name.endsWith(".webp") ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.maxAge(Duration.ofDays(1)))
                .header("X-Content-Type-Options", "nosniff").body(bytes);
    }
}
