package com.example.demo.lionsden;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Read-only gateway to fixed sports-data feeds; no arbitrary user-supplied URLs. */
@RestController
public class FanDataController {
    private static final String SITE = "https://site.api.espn.com/apis/site/v2/sports/football/nfl";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final ConcurrentMap<String, Snapshot> cache = new ConcurrentHashMap<>();
    private record Snapshot(String body, Instant fetched) {}

    @GetMapping(value = "/fan-data/{feed}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> feed(@PathVariable String feed,
            @RequestParam(defaultValue = "0") int season) {
        int year = season == 0 ? Year.now().getValue() : season;
        if (year < 2020 || year > Year.now().getValue() + 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid season");
        }
        String url = switch (feed) {
            case "schedule" -> SITE + "/teams/8/schedule?season=" + year + "&seasontype=2";
            case "roster" -> SITE + "/teams/8/roster?limit=100";
            case "depth" -> SITE + "/teams/8/depthcharts";
            case "team" -> SITE + "/teams/8?enable=leaders,stats,record";
            case "standings" -> "https://site.api.espn.com/apis/v2/sports/football/nfl/standings?season=" + year + "&type=by-division";
            case "injuries" -> SITE + "/injuries?limit=1000";
            case "news" -> SITE + "/news?team=8&limit=12";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown feed");
        };
        Snapshot saved = cache.get(url);
        if (saved != null && saved.fetched().plusSeconds(300).isAfter(Instant.now())) {
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(saved.body());
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json").header("User-Agent", "LionsDen-classroom-project/2.0").GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            String body = response.body();
            if (response.statusCode() != 200 || body == null || !body.stripLeading().startsWith("{")) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Sports feed temporarily unavailable");
            }
            cache.put(url, new Snapshot(body, Instant.now()));
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Sports feed interrupted", ex);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Sports feed temporarily unavailable", ex);
        }
    }
}
