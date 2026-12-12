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
            .defaultHeader("User-Agent", "ScamLensAI/1.0 (student project; public-source company lookup)")
            .build();

    @GetMapping("/search")
    public Map<String,Object> search(@RequestParam String name) {
        String query = name == null ? "" : name.trim();
        if (query.length() < 2) throw new IllegalArgumentException("Enter at least 2 characters for the company name.");
        if (query.length() > 120) throw new IllegalArgumentException("Company name is too long.");
        try {
            String searchUrl = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search="
                    + UriUtils.encodeQueryParam(query, StandardCharsets.UTF_8)
                    + "&language=en&format=json&limit=1";
            Map<?,?> search = http.get().uri(searchUrl).retrieve().body(Map.class);
            Object hitList = search.get("search");
            List<?> hits = hitList instanceof List<?> list ? list : List.of();
            if (hits.isEmpty()) return unavailable(query, "No matching Wikidata entity was found.");
            Map<?,?> hit = (Map<?,?>) hits.get(0);
            String id = String.valueOf(hit.get("id"));
            String label = hit.get("label") == null ? query : String.valueOf(hit.get("label"));
            String description = hit.get("description") == null ? "" : String.valueOf(hit.get("description"));

            String sparql = "PREFIX wd: <http://www.wikidata.org/entity/> PREFIX wdt: <http://www.wikidata.org/prop/direct/> PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#> "
                    + "SELECT ?website ?websiteLabel ?hqLabel ?countryLabel ?industryLabel ?founded ?employees WHERE { "
                    + "OPTIONAL { wd:"+id+" wdt:P856 ?website. } "
                    + "OPTIONAL { wd:"+id+" wdt:P159 ?hq. ?hq rdfs:label ?hqLabel. FILTER(LANG(?hqLabel)='en') } "
                    + "OPTIONAL { wd:"+id+" wdt:P17 ?country. ?country rdfs:label ?countryLabel. FILTER(LANG(?countryLabel)='en') } "
                    + "OPTIONAL { wd:"+id+" wdt:P452 ?industry. ?industry rdfs:label ?industryLabel. FILTER(LANG(?industryLabel)='en') } "
                    + "OPTIONAL { wd:"+id+" wdt:P571 ?founded. } "
                    + "OPTIONAL { wd:"+id+" wdt:P1128 ?employees. } } LIMIT 1";
            String sparqlUrl = "https://query.wikidata.org/sparql?format=json&query="
                    + UriUtils.encodeQueryParam(sparql, StandardCharsets.UTF_8);
            Map<?,?> response = http.get().uri(sparqlUrl).retrieve().body(Map.class);
            Map<?,?> results = (Map<?,?>) response.get("results");
            List<?> bindings = results == null ? List.of() : (List<?>) results.get("bindings");
            Map<?,?> row = bindings.isEmpty() ? Map.of() : (Map<?,?>) bindings.get(0);

            Map<String,Object> out = new LinkedHashMap<>();
            out.put("searchedName", query); out.put("name", label); out.put("description", description);
            out.put("wikidataId", id);
            out.put("website", value(row,"website")); out.put("headquarters", value(row,"hqLabel"));
            out.put("country", value(row,"countryLabel")); out.put("industry", value(row,"industryLabel"));
            out.put("founded", dateOnly(value(row,"founded"))); out.put("employees", value(row,"employees"));
            out.put("employeeNote", value(row,"employees").isBlank() ? "No employee-count figure was found in this public record." : "Published figure in Wikidata; reporting date may need separate verification.");
            out.put("layoffs", List.of());
            out.put("layoffNote", "No verified layoff dataset is connected in this version. Check the source links below; absence of records does not mean there were no layoffs.");
            out.put("sources", List.of(
                    Map.of("label","Wikidata entity record","url","https://www.wikidata.org/wiki/"+id),
                    Map.of("label","Wikidata Query Service","url","https://query.wikidata.org/"),
                    Map.of("label","Layoffs news search","url","https://www.google.com/search?q="+UriUtils.encodeQueryParam(label+" layoffs",StandardCharsets.UTF_8)),
                    Map.of("label","Company registration search","url","https://www.google.com/search?q="+UriUtils.encodeQueryParam(label+" company registration",StandardCharsets.UTF_8))
            ));
            out.put("lastChecked", Instant.now().toString());
            out.put("coverageNote", "Public-source coverage is incomplete. Verify important facts with the company and official registries.");
            return out;
        } catch (Exception ex) {
            return unavailable(query, "Public company data could not be retrieved right now. Please retry later.");
        }
    }

    private String value(Map<?,?> row, String key) {
        Object item = row.get(key);
        if (!(item instanceof Map<?,?> map)) return "";
        Object v = map.get("value"); return v == null ? "" : String.valueOf(v);
    }
    private String dateOnly(String value) { return value.length() >= 10 ? value.substring(0,10) : value; }
    private Map<String,Object> unavailable(String query, String message) {
        Map<String,Object> out = new LinkedHashMap<>();
        out.put("searchedName", query); out.put("error", message); out.put("sources", List.of());
        out.put("lastChecked", Instant.now().toString()); return out;
    }
}
