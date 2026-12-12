package com.scamlens;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/company")
@CrossOrigin
public class CompanyIntelligenceController {

    private final RestClient http = RestClient.builder()
            .defaultHeader("User-Agent",
                    "ScamLensAI/1.0 (student project; public-source company lookup)")
            .defaultHeader("Accept", "application/json")
            .build();

    @GetMapping("/search")
    public Map<String, Object> search(@RequestParam String name) {

        String query = name == null ? "" : name.trim();

        if (query.length() < 2) {
            throw new IllegalArgumentException(
                    "Enter at least 2 characters for the company name.");
        }

        if (query.length() > 120) {
            throw new IllegalArgumentException("Company name is too long.");
        }

        try {
            // STEP 1: Search company in Wikidata
            String searchUrl =
                    "https://www.wikidata.org/w/api.php?action=wbsearchentities"
                    + "&search=" + UriUtils.encodeQueryParam(
                            query, StandardCharsets.UTF_8)
                    + "&language=en&format=json&limit=1";

            Map<?, ?> search = http.get()
                    .uri(searchUrl)
                    .retrieve()
                    .body(Map.class);

            if (search == null) {
                return unavailable(query, "Empty response from Wikidata.");
            }

            Object hitList = search.get("search");

            List<?> hits = hitList instanceof List<?> list
                    ? list : List.of();

            if (hits.isEmpty()) {
                return unavailable(query,
                        "No matching company was found in Wikidata.");
            }

            Map<?, ?> hit = (Map<?, ?>) hits.get(0);

            String id = String.valueOf(hit.get("id"));

            String label = hit.get("label") == null
                    ? query : String.valueOf(hit.get("label"));

            String description = hit.get("description") == null
                    ? "" : String.valueOf(hit.get("description"));

            // STEP 2: Fetch public company details
            String sparql =
                    "PREFIX wd: <http://www.wikidata.org/entity/> "
                    + "PREFIX wdt: <http://www.wikidata.org/prop/direct/> "
                    + "PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#> "

                    + "SELECT ?website ?hqLabel ?countryLabel "
                    + "?industryLabel ?founded ?employees WHERE { "

                    + "OPTIONAL { wd:" + id + " wdt:P856 ?website. } "

                    + "OPTIONAL { wd:" + id
                    + " wdt:P159 ?hq. "
                    + "?hq rdfs:label ?hqLabel. "
                    + "FILTER(LANG(?hqLabel)='en') } "

                    + "OPTIONAL { wd:" + id
                    + " wdt:P17 ?country. "
                    + "?country rdfs:label ?countryLabel. "
                    + "FILTER(LANG(?countryLabel)='en') } "

                    + "OPTIONAL { wd:" + id
                    + " wdt:P452 ?industry. "
                    + "?industry rdfs:label ?industryLabel. "
                    + "FILTER(LANG(?industryLabel)='en') } "

                    + "OPTIONAL { wd:" + id + " wdt:P571 ?founded. } "

                    + "OPTIONAL { wd:" + id + " wdt:P1128 ?employees. } "

                    + "} LIMIT 1";

            String sparqlUrl =
                    "https://query.wikidata.org/sparql?format=json&query="
                    + UriUtils.encodeQueryParam(
                            sparql, StandardCharsets.UTF_8);

            Map<?, ?> response = http.get()
                    .uri(sparqlUrl)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                return unavailable(query,
                        "Empty response from Wikidata Query Service.");
            }

            Map<?, ?> results = (Map<?, ?>) response.get("results");

            List<?> bindings = results == null
                    ? List.of()
                    : (List<?>) results.get("bindings");

            Map<?, ?> row = bindings.isEmpty()
                    ? Map.of()
                    : (Map<?, ?>) bindings.get(0);

            // STEP 3: Prepare company information
            Map<String, Object> out = new LinkedHashMap<>();

            out.put("searchedName", query);
            out.put("name", label);
            out.put("description", description);
            out.put("wikidataId", id);

            out.put("website", value(row, "website"));
            out.put("headquarters", value(row, "hqLabel"));
            out.put("country", value(row, "countryLabel"));
            out.put("industry", value(row, "industryLabel"));
            out.put("founded", dateOnly(value(row, "founded")));
            out.put("employees", value(row, "employees"));

            out.put("employeeNote",
                    value(row, "employees").isBlank()
                    ? "No employee-count figure was found in this public record."
                    : "Published figure in Wikidata. Reporting date needs verification.");

            out.put("layoffs", List.of());

            out.put("layoffNote",
                    "No verified layoff dataset is connected yet. "
                    + "Absence of records does not mean there were no layoffs.");

            // STEP 4: Public source links
            out.put("sources", List.of(

                    Map.of(
                            "label", "Wikidata company record",
                            "url", "https://www.wikidata.org/wiki/" + id
                    ),

                    Map.of(
                            "label", "Wikidata Query Service",
                            "url", "https://query.wikidata.org/"
                    ),

                    Map.of(
                            "label", "Company layoffs search",
                            "url", "https://www.google.com/search?q="
                                    + UriUtils.encodeQueryParam(
                                            label + " layoffs",
                                            StandardCharsets.UTF_8)
                    ),

                    Map.of(
                            "label", "Company registration search",
                            "url", "https://www.google.com/search?q="
                                    + UriUtils.encodeQueryParam(
                                            label + " company registration",
                                            StandardCharsets.UTF_8)
                    )
            ));

            out.put("lastChecked", Instant.now().toString());

            out.put("coverageNote",
                    "Public-source coverage is incomplete. "
                    + "Verify important facts with the company "
                    + "and official registries.");

            return out;

        } catch (Exception ex) {

            // Print actual error in Railway deployment logs
            System.err.println("========== COMPANY LOOKUP ERROR ==========");
            System.err.println("Company: " + query);
            System.err.println("Error type: "
                    + ex.getClass().getSimpleName());
            System.err.println("Error message: " + ex.getMessage());
            ex.printStackTrace();
            System.err.println("==========================================");

            return unavailable(query,
                    "Company lookup failed: "
                    + ex.getClass().getSimpleName()
                    + ". Check Railway Deploy Logs.");
        }
    }

    private String value(Map<?, ?> row, String key) {

        Object item = row.get(key);

        if (!(item instanceof Map<?, ?> map)) {
            return "";
        }

        Object v = map.get("value");

        return v == null ? "" : String.valueOf(v);
    }

    private String dateOnly(String value) {

        return value.length() >= 10
                ? value.substring(0, 10)
                : value;
    }

    private Map<String, Object> unavailable(
            String query, String message) {

        Map<String, Object> out = new LinkedHashMap<>();

        out.put("searchedName", query);
        out.put("error", message);
        out.put("sources", List.of());
        out.put("lastChecked", Instant.now().toString());

        return out;
    }
}

