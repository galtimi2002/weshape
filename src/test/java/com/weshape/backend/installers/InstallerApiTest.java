package com.weshape.backend.installers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Installers API")
class InstallerApiTest {

    private static final String ADA = "Bearer dev:ada:ada@weshape.energy";
    private static final Path FILE;

    static {
        try {
            FILE = InstallerTestFiles.write(Files.createTempDirectory("installers-api"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void files(DynamicPropertyRegistry registry) {
        registry.add("weshape.installers.file", FILE::toString);
    }

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("the list needs a signed-in user")
    void signedIn() throws Exception {
        mockMvc.perform(get("/api/v1/installers").param("country", "RO")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a country: its companies alphabetical, its regions, and each company's details")
    void country() throws Exception {
        mockMvc.perform(get("/api/v1/installers").param("country", "ro").param("lang", "hu").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.country").value("RO"))
                .andExpect(jsonPath("$.regionType").value("county"))
                .andExpect(jsonPath("$.regions.length()").value(42))
                .andExpect(jsonPath("$.regions[?(@.code == 'RO-CJ')].name").value(org.hamcrest.Matchers.contains("Kolozs megye")))
                .andExpect(jsonPath("$.companies.length()").value(3))
                .andExpect(jsonPath("$.companies[0].name").value("Aer Cald"))
                .andExpect(jsonPath("$.companies[0].regions.length()").value(0))
                .andExpect(jsonPath("$.companies[0].about").value("Hőszivattyúk."))
                .andExpect(jsonPath("$.companies[2].name").value("SolarNord SRL"))
                .andExpect(jsonPath("$.companies[2].regions[0].code").value("RO-AB"))
                .andExpect(jsonPath("$.companies[2].regions[0].name").value("Fehér megye"))
                .andExpect(jsonPath("$.companies[2].regions[1].name").value("Kolozs megye"))
                .andExpect(jsonPath("$.companies[2].logo").value("/api/v1/installers/logos/solarnord.png"))
                .andExpect(jsonPath("$.companies[2].phone").value("+40 264 123 456"))
                .andExpect(jsonPath("$.companies[2].website").value("https://solarnord.ro"))
                .andExpect(jsonPath("$.companies[2].about").value("Solar panels since 2015."))
                .andExpect(jsonPath("$.companies[2].consent").doesNotExist());
    }

    @Test
    @DisplayName("a region and systems narrow the list")
    void filters() throws Exception {
        mockMvc.perform(get("/api/v1/installers").param("country", "RO").param("region", "RO-AB")
                        .param("system", "AIR_HEAT_PUMP", "BATTERY").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companies.length()").value(2))
                .andExpect(jsonPath("$.companies[0].id").value("aer-cald"))
                .andExpect(jsonPath("$.companies[1].id").value("solarnord"));
    }

    @Test
    @DisplayName("each country says what its regions are called; one with none has an empty list")
    void regionTypes() throws Exception {
        mockMvc.perform(get("/api/v1/installers").param("country", "US").header("Authorization", ADA))
                .andExpect(jsonPath("$.regionType").value("state"))
                .andExpect(jsonPath("$.regions.length()").value(51));
        mockMvc.perform(get("/api/v1/installers").param("country", "DE").header("Authorization", ADA))
                .andExpect(jsonPath("$.regionType").value("land"));
        mockMvc.perform(get("/api/v1/installers").param("country", "VA").header("Authorization", ADA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regionType").doesNotExist())
                .andExpect(jsonPath("$.regions.length()").value(0));
    }

    @Test
    @DisplayName("a wrong country, region or system is a 400")
    void wrong() throws Exception {
        mockMvc.perform(get("/api/v1/installers").param("country", "RO").param("region", "Cluj").header("Authorization", ADA))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/installers").param("country", "Romania").header("Authorization", ADA))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/installers").param("country", "RO").param("system", "CLEAN_COOKING")
                        .header("Authorization", ADA))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("logos are public pictures; anything else is a 404")
    void logos() throws Exception {
        mockMvc.perform(get("/api/v1/installers/logos/solarnord.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(InstallerTestFiles.PNG));
        mockMvc.perform(get("/api/v1/installers/logos/missing.png")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/installers/logos/companies.json")).andExpect(status().isNotFound());
    }
}
