# Sensitivity: how robust are the results

Decided with Gál Timea, 2026-11-22. A page after the option pages, as page 8 of the sample report.

## What the page shows

1. **Payback when energy prices change:** every ranked option at −40%, −20%, today's prices, +20%
   and +40%. The change applies to the energy each option saves (electricity for solar, the fuel it
   replaces for heating and hot water); equipment prices stay the same. From there the +3% a year,
   the panels' wear and the parts bought again are counted as on the option pages. "20+" when it does
   not pay back within 20 years.
2. **Heating, only the fuel changes:** for heat pumps and boilers (ranked or not), only the price of
   what the person heats with today changes; what the new system uses stays the same. This shows, for
   example, when a heat pump that costs more to run today would start to pay.
3. **Does the ranking hold?** Each of the eight weights counts 20% more, then 20% less (scaled back to
   100%): does the first option change? Plus the option whose payback spreads the most.
4. **What would change the result:** the first option under each other priority (expert's weights),
   a heating option that would pay if its fuel became 40% dearer, options waiting for a price, and a
   quote from a company (installation: coming soon on our website, `Installers.SOON`).
5. **Confidence by option** (our judgement, fixed rules): yield and resource high from data at the
   place (PVGIS, the bills), medium from maps or typical figures (wind); economics medium on researched
   shop prices, low on our own estimates or a battery; overall the lower of the two. One line on the
   main uncertainty.

## Code

`report/Sensitivity.java` (the figures), `report/SensitivityPage.java` (the page),
`Ranking.Result.candidates()` and `Ranking.Cash` (what the money needs besides price and saving),
`SensitivityTest`.
