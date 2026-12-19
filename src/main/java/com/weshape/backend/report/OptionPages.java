package com.weshape.backend.report;

import com.weshape.backend.prices.CountryTable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The option pages (Gál Timea, 2026-11-22): only the options in the ranked options table get a page, best first, and the
 * page's title carries the option's number from that table ("2. Air-to-water heat pump"); where one page holds
 * several ranked variants (rooftop solar with and without a battery), each column is numbered too and the title
 * gives all the numbers ("1. and 3. Rooftop solar"). Options that do not suit the home, or that wait for a price,
 * are named with the reason on page 1 and on the ranking page, without a page of their own.
 */
final class OptionPages {

    private record Page(int rank, String html) {
    }

    private OptionPages() {
    }

    static List<String> of(Ranking.Result ranking, ReportFormat f, ReportFormat usd, CountryTable table,
                           RooftopSolar.Result roof, double[] pvoutMonthly, BalconySolar.Result balcony, String country,
                           SolarWaterHeater.Result water, HeatPumpOption.Result heat, BoilerOption.Result boilers,
                           OtherOptions.Result other, boolean withGenerator) {
        List<Page> pages = new ArrayList<>();
        if (roof != null && roof.status() == RooftopSolar.Status.SHOWN) {
            List<RooftopSolar.Variant> v = ranked(ranking, roof.variants(), x -> Ranking.rooftopName(roof, x));
            if (!v.isEmpty()) {
                RooftopSolar.Result only = new RooftopSolar.Result(roof.status(), roof.roofPlaneM2(), roof.roofKwp(),
                        roof.roofNotes(), roof.yieldPerKwp(), roof.perWatt(), v, roof.shade());
                String html = new RooftopSolarPage(only, f, usd, pvoutMonthly, table, withGenerator).html();
                List<Integer> ranks = ranks(ranking, v, x -> Ranking.rooftopName(roof, x));
                for (RooftopSolar.Variant x : v) {
                    html = column(html, RooftopSolarPage.title(x), ranking.rank(Ranking.rooftopName(roof, x)));
                }
                pages.add(new Page(ranks.get(0), title(html, "Rooftop solar",
                        v.size() == 1 ? number(ranks) + " " + Ranking.rooftopName(roof, v.get(0)) : number(ranks) + " Rooftop solar")));
            }
        }
        if (balcony != null && balcony.status() == BalconySolar.Status.SHOWN) {
            Integer rank = ranking.rank(Ranking.balconyName(balcony));
            if (rank != null) {
                pages.add(new Page(rank, title(new BalconySolarPage(balcony, f, usd, country, table).html(), "Balcony solar",
                        rank + ". " + Ranking.balconyName(balcony))));
            }
        }
        if (water != null && water.status() == SolarWaterHeater.Status.SHOWN) {
            Integer rank = ranking.rank(Ranking.WATER_NAME);
            if (rank != null) {
                pages.add(new Page(rank, title(new SolarWaterHeaterPage(water, f, usd, table).html(), "Solar water heater",
                        rank + ". " + Ranking.WATER_NAME)));
            }
        }
        if (heat != null && heat.status() == HeatPumpOption.Status.SHOWN) {
            List<HeatPumpOption.Variant> v = ranked(ranking, heat.variants(), HeatPumpPage::title);
            if (!v.isEmpty()) {
                HeatPumpOption.Result only = new HeatPumpOption.Result(heat.status(), heat.zone(), heat.heatKwh(),
                        heat.fuelCost(), heat.fuelCo2Kg(), heat.replaced(), heat.electricityPrice(), heat.currency(),
                        heat.basis(), heat.region(), v, heat.heatTodayKwh(), heat.costToday(), heat.wanted());
                String html = new HeatPumpPage(only, f, usd, table).html();
                List<Integer> ranks = ranks(ranking, v, HeatPumpPage::title);
                for (HeatPumpOption.Variant x : v) html = column(html, HeatPumpPage.title(x), ranking.rank(HeatPumpPage.title(x)));
                pages.add(new Page(ranks.get(0), title(html, "Heat pump",
                        v.size() == 1 ? number(ranks) + " " + HeatPumpPage.title(v.get(0)) : number(ranks) + " Heat pumps")));
            }
        }
        if (boilers != null && boilers.status() == BoilerOption.Status.SHOWN) {
            Function<BoilerOption.Variant, String> name = x -> BoilerPage.title(x.kind());
            List<BoilerOption.Variant> v = ranked(ranking, boilers.variants(), name);
            if (!v.isEmpty()) {
                BoilerOption.Result only = new BoilerOption.Result(boilers.status(), boilers.zone(), boilers.heatKwh(),
                        boilers.fuelCost(), boilers.fuelCo2Kg(), boilers.replaced(), boilers.currency(), boilers.basis(),
                        boilers.region(), v, boilers.heatTodayKwh(), boilers.costToday(), boilers.wanted());
                String html = new BoilerPage(only, f, usd, table).html();
                List<Integer> ranks = ranks(ranking, v, name);
                for (BoilerOption.Variant x : v) html = column(html, name.apply(x), ranking.rank(name.apply(x)));
                pages.add(new Page(ranks.get(0), title(html, "Wood and pellet boilers",
                        v.size() == 1 ? number(ranks) + " " + name.apply(v.get(0)) : number(ranks) + " Wood and pellet boilers")));
            }
        }
        if (other != null && other.wind().status() == OtherOptions.WindStatus.SHOWN) {
            Integer rank = ranking.rank(Ranking.WIND_NAME);
            if (rank != null) {
                pages.add(new Page(rank, new OtherOptionsPage(other, f, usd).windPage(rank + ". " + Ranking.WIND_NAME)));
            }
        }
        pages.sort(Comparator.comparingInt(Page::rank));
        return pages.stream().map(Page::html).toList();
    }

    /** The variants that are in the ranking, in their own order. */
    static <V> List<V> ranked(Ranking.Result ranking, List<V> variants, Function<V, String> name) {
        return variants.stream().filter(v -> ranking.rank(name.apply(v)) != null).toList();
    }

    static <V> List<Integer> ranks(Ranking.Result ranking, List<V> variants, Function<V, String> name) {
        return variants.stream().map(v -> ranking.rank(name.apply(v))).sorted().toList();
    }

    /** "2.", "1. and 3.", "1., 2. and 4.". */
    static String number(List<Integer> ranks) {
        List<String> n = ranks.stream().map(r -> r + ".").toList();
        if (n.size() == 1) return n.get(0);
        return String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.get(n.size() - 1);
    }

    /** The page's first heading, with its number. */
    static String title(String html, String old, String title) {
        String from = "<h1>" + esc(old) + "</h1>";
        if (!html.startsWith(from)) throw new IllegalStateException("Page does not start with " + from);
        return "<h1>" + esc(title) + "</h1>" + html.substring(from.length());
    }

    /** A column's heading, with its number. */
    static String column(String html, String title, Integer rank) {
        if (rank == null) return html;
        String from = "<th class=\"head\">" + esc(title);
        return html.replace(from, "<th class=\"head\">" + rank + ". " + esc(title));
    }
}
