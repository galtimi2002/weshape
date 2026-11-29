package com.weshape.backend.places;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Address search (Geoapify)")
class PlaceSearchTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    @DisplayName("an address reads as the app expects: street and number, village, town, country code")
    void address() throws Exception {
        JsonNode body = json.readTree("""
                {"results":[{"lat":46.7540,"lon":23.5797,"result_type":"building","street":"Strada Zorilor",
                  "housenumber":"37","suburb":"Zorilor","city":"Cluj-Napoca","county":"Cluj","country":"Romania",
                  "country_code":"ro","distance":12.5}]}""");
        JsonNode f = PlaceSearch.convert(body, false).get("features").get(0);
        assertThat(f.at("/geometry/coordinates/0").asDouble()).isEqualTo(23.5797);
        JsonNode p = f.get("properties");
        assertThat(p.get("street").asText()).isEqualTo("Strada Zorilor");
        assertThat(p.get("housenumber").asText()).isEqualTo("37");
        assertThat(p.get("district").asText()).isEqualTo("Zorilor");
        assertThat(p.get("city").asText()).isEqualTo("Cluj-Napoca");
        assertThat(p.get("countrycode").asText()).isEqualTo("RO");
        assertThat(p.get("osm_key").asText()).isEqualTo("building");
    }

    @Test
    @DisplayName("a country keeps its box as [west, north, east, south]; a settlement only drops the street")
    void areas() throws Exception {
        JsonNode country = json.readTree("""
                {"results":[{"lat":45.9,"lon":24.9,"result_type":"country","name":"Romania","country":"Romania",
                  "country_code":"ro","bbox":{"lon1":20.26,"lat1":43.62,"lon2":29.76,"lat2":48.27}}]}""");
        JsonNode p = PlaceSearch.convert(country, false).at("/features/0/properties");
        assertThat(p.has("name")).isFalse();
        assertThat(p.get("extent").toString()).isEqualTo("[20.26,48.27,29.76,43.62]");
        assertThat(p.get("osm_key").asText()).isEqualTo("place");

        JsonNode street = json.readTree("""
                {"results":[{"lat":46.75,"lon":23.58,"result_type":"street","name":"Strada Zorilor","street":"Strada Zorilor",
                  "city":"Cluj-Napoca","country":"Romania","country_code":"ro"}]}""");
        JsonNode s = PlaceSearch.convert(street, true).at("/features/0/properties");
        assertThat(s.has("street")).isFalse();
        assertThat(s.get("city").asText()).isEqualTo("Cluj-Napoca");
    }

    @Test
    @DisplayName("without a key (tests, or not set up on the server) it says so instead of calling out")
    void noKey() {
        PlaceSearch search = new PlaceSearch("", PlaceSearch.DEFAULT_URL, com.weshape.backend.alerts.IncidentAlerts.none());
        assertThat(search.available()).isFalse();
        assertThatThrownBy(() -> search.search("Cluj", "en", null, null))
                .isInstanceOf(PlaceSearch.PlacesUnavailableException.class);
    }
}
