# Generator fuel in kWh (KAN-216)

Decided with Gál Timea, 2026-12-19. Code: `calc/GeneratorFuel.java`, used by `report/Baseline.java`.

## What the app asks

For a generator: what is spent on its fuel a month, what a litre (or a US gallon) of it costs, and
since KAN-216 what it runs on: diesel, petrol or "I don't know".

## From money to litres

    litres a year = money a month × 12 ÷ price of a litre

Example: 250 RON a month at 7.50 RON/l → 3,000 RON a year ÷ 7.50 = 400 l.

## Energy in a litre of fuel

Net calorific value [G1] × density [G2] ÷ 3.6 (1 kWh = 3.6 MJ):

| Fuel   | MJ/kg [G1] | kg/l [G2]                         | MJ/l  | kWh/l |
|--------|-----------:|-----------------------------------|------:|------:|
| Diesel | 43.0       | 0.835 (middle of 0.833–0.837)     | 35.91 | 9.97  |
| Petrol | 44.3       | 0.7495 (middle of 0.743–0.756)    | 33.20 | 9.22  |

The report shows this figure next to the electricity ("kWh in the fuel"), for information.

## Electricity a litre gives

A small generator turns only part of the fuel into electricity. The report counts this figure: it is
what solar, batteries or the mains would replace. Makers' data:

- **Petrol, Honda EU22i** [G3]: rated output 1,800 W, 3.6 L tank.
  - Rated load: 3.2 h a tank → 1.8 kW × 3.2 h = 5.76 kWh from 3.6 l → **1.6 kWh/l** (≈ 17% of 9.22).
  - ¼ load: 8.1 h a tank → 0.45 kW × 8.1 h = 3.65 kWh from 3.6 l → **1.0 kWh/l** (≈ 11%).
- **Diesel, Yanmar YDG3700V** [G4]: 3.0 kVA continuous, single phase (power factor 100%, so 3.0 kW),
  13 L tank, 10.5 h at full capacity.
  - 13 l ÷ 10.5 h = 1.24 l/h; 3.0 kW ÷ 1.24 l/h → **2.4 kWh/l** (≈ 24% of 9.97).
  - The larger YDG5500V (4.5 kVA, 7.5 h on 13 l) gives 2.6 kWh/l; we keep the smaller one, nearer a home.

Ranges used (low – used – high):

| Fuel   | kWh/l          | Why |
|--------|----------------|-----|
| Petrol | 1.0 – 1.3 – 1.6 | ¼ load to rated load [G3]; used: the middle |
| Diesel | 2.0 – 2.2 – 2.4 | full load [G4]; low end [Judgement, WeShape]: 2.4 × 1.3/1.6 ≈ 2.0, the petrol generator's half-load share; used: the middle |

"I don't know" and answers from before the question: petrol, and the report says so.

Example: 400 l of petrol → 400 – 520 – 640 kWh of electricity; 400 l of diesel → 800 – 880 – 960 kWh.

## Where it counts

- Page 2 ("Today"): the generator's line shows litres, the electricity (range) and the energy in the
  fuel; its price per kWh of electricity; its CO₂.
- The electricity solar, wind and the ranking work from is the mains' kWh plus the generator's, at the
  average price of the two by kWh (`Baseline.homeElectricity`).
- CO₂: the fuel burnt (its energy, kWh in the fuel) × the fuel's factor (`Co2`: diesel as gas/diesel
  oil, petrol as motor gasoline). The petrol supply chain is taken as gas oil's until checked.

## Sources

- G1 IPCC 2006 Guidelines, default net calorific values: gas/diesel oil 43.0 TJ/Gg, motor gasoline
  44.3 TJ/Gg; as listed in Commission Implementing Regulation (EU) 2018/2066, Annex VI, Table 1
  (https://www.legislation.gov.uk/eur/2018/2066/annex/VI/data.pdf).
- G2 EU reference fuels for vehicle testing, density at 15 °C: petrol E5 743–756 kg/m³ (Regulation (EC)
  No 692/2008, Annex IX, https://legislation.gov.uk/eur/2008/692/annex/IX), diesel B7 833–837 kg/m³
  (Regulation (EU) No 582/2011, Annex IX, https://legislation.gov.uk/eur/2011/582/annex/IX/data.xht).
- G3 Honda EU22i leaflet (Honda UK): rated output 1,800 W, tank 3.6 L, operating time 3.2–8.1 h from
  rated to 25% load (https://honda.co.uk/content/dam/local/uk/brochures/industrial/EU22i%20Generator%20Launch%20Leaflet.pdf).
- G4 Yanmar YDG Series brochure (Yanmar Europe): YDG3700V 3.0 kVA continuous, 13 L, 10.5 h; YDG5500V
  4.5 kVA, 13 L, 7.5 h; "can be used at full capacity for up to 10,5 hours"
  (https://www.yanmar.com/eu/industrial/wp-content/uploads/sites/11/2021/12/YDG-Series-LR-V0222-210313-25003.pdf);
  rated power factor 100% for single phase (https://www.yanmar.com/sg/powerproducts/products/diesel_generators/ydgseries/).
