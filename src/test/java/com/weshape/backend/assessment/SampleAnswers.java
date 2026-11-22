package com.weshape.backend.assessment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * A finished assessment as the app sends it (HomeAnswers.toJson in the app): the house of the sample
 * report, heated by gas, with mains electricity, the roof and a balcony free, a chimney on the back
 * of the roof.
 */
public final class SampleAnswers {

    static final String JSON = """
            {
              "screen": "newThing",
              "unitSystem": "metric",
              "audience": "home",
              "place": {"lat": 46.7712, "lon": 23.5897, "title": "Strada X 29", "detail": "Cluj-Napoca"},
              "uses": ["appliances", "cooking", "heating", "hotWater"],
              "type": "house",
              "floors": 2,
              "people": 4,
              "area": 120,
              "areaSet": true,
              "era": "from1960",
              "material": "brick",
              "renovations": ["windows"],
              "renovationAge": {"windows": "middle"},
              "wallInsulation": "thin",
              "roofInsulation": "none",
              "floorInsulation": "unknown",
              "windows": "doubleOld",
              "sources": ["mains", "pipedGas"],
              "months": [0, 1, 2],
              "useAverage": false,
              "useYear": false,
              "electricityYearKwh": null,
              "paidYear": null,
              "gasUseYear": false,
              "gasYearAmount": null,
              "gasYearPaid": null,
              "electricityKwh": [420, 390, 360],
              "electricityAverageKwh": null,
              "paid": [567, 527, 486],
              "paidAverage": null,
              "currency": "RON",
              "gasUnit": "m3",
              "gasAmount": [250, 220, 180],
              "gasPaid": [840, 740, 600],
              "cuts": "monthly",
              "cutLength": "hours",
              "independent": false,
              "firewoodAmount": null,
              "firewoodUnit": null,
              "firewoodKind": null,
              "firewoodPrice": null,
              "pelletsAmount": null,
              "pelletsUnit": null,
              "pelletBagKg": null,
              "gasBottlesPerMonth": null,
              "bottleSize": null,
              "bottleUnit": null,
              "bottleLitres": null,
              "districtPerMonth": null,
              "districtHeatAmount": null,
              "districtUnit": "kwh",
              "districtNotOnBill": false,
              "spaces": ["roof", "balcony"],
              "sizes": {"roof": {"size": "medium", "m2": null}, "balcony": {"size": "small", "m2": null}},
              "facing": "south",
              "balconyFacing": "south",
              "ownership": "own",
              "handsOn": "little",
              "priority": "upfront",
              "animals": [],
              "animalCounts": {},
              "foodWastePerWeek": null,
              "foodWasteUnit": null,
              "cropArea": {},
              "cropUnit": null,
              "river": null,
              "wind": null,
              "excludeSomewhere": true,
              "roofShape": "gable",
              "zones": ["roofBack"],
              "missing": [],
              "newThing": false,
              "keeps": {"roofBack": {"whys": ["chimney"], "windowW": null, "windowH": null}}
            }
            """;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** A fresh copy to change in a test. */
    public static ObjectNode answers() {
        try {
            return (ObjectNode) MAPPER.readTree(JSON);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SampleAnswers() {
    }
}
