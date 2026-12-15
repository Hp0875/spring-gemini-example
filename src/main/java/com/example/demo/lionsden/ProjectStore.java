package com.example.demo.lionsden;

import com.google.cloud.datastore.*;
import com.google.cloud.Timestamp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class ProjectStore {
    private final Datastore db;
    public ProjectStore(@Value("${GOOGLE_CLOUD_PROJECT:${spring.cloud.gcp.project-id:}}") String project) {
        DatastoreOptions.Builder options = DatastoreOptions.newBuilder();
        if (!project.isBlank()) options.setProjectId(project);
        db = options.build().getService();
    }
    private Key accountKey(String username) {
        return db.newKeyFactory().setKind("LionsDenAccount").newKey(username);
    }
    public Entity account(String username) { return db.get(accountKey(username)); }
    public void register(String username, String hash, String first, String last, String email) {
        db.add(Entity.newBuilder(accountKey(username)).set("passwordHash", StringValue.newBuilder(hash).setExcludeFromIndexes(true).build())
            .set("firstName", first).set("lastName", last).set("email", email).build());
    }
    public void update(String username, String first, String last, String email) {
        // Preserve the password hash and update only the profile fields.
        Entity old = Objects.requireNonNull(account(username));
        db.update(Entity.newBuilder(old).set("firstName", first).set("lastName", last).set("email", email).build());
    }
    public Map<String,String> profile(String username) {
        Entity e = Objects.requireNonNull(account(username));
        return Map.of("username", username, "firstName", e.getString("firstName"),
            "lastName", e.getString("lastName"), "email", e.getString("email"));
    }
    public Plan save(String username, String opponent, String venue, int fans, int budget, String preferences, String result) {
        String id = UUID.randomUUID().toString();
        Key key = db.newKeyFactory().addAncestor(PathElement.of("LionsDenAccount", username))
            .setKind("LionsDenPlan").newKey(id);
        Timestamp now = Timestamp.now();
        // Long text is deliberately not indexed (Datastore index size limits).
        db.add(Entity.newBuilder(key).set("opponent", opponent).set("venue", venue).set("fans", fans).set("budget", budget)
            .set("preferences", StringValue.newBuilder(preferences).setExcludeFromIndexes(true).build())
            .set("result", StringValue.newBuilder(result).setExcludeFromIndexes(true).build())
            .set("created", now).build());
        return new Plan(id, opponent, venue, fans, budget, preferences, result, now.toString());
    }
    public List<Plan> history(String username) {
        // An ancestor query restricts results to the signed-in user's account.
        Query<Entity> query = Query.newEntityQueryBuilder().setKind("LionsDenPlan")
            .setFilter(StructuredQuery.PropertyFilter.hasAncestor(accountKey(username))).build();
        QueryResults<Entity> rows = db.run(query);
        List<Plan> plans = new ArrayList<>();
        while (rows.hasNext()) {
            Entity e = rows.next();
            plans.add(new Plan(e.getKey().getName(), e.getString("opponent"), e.getString("venue"), (int)e.getLong("fans"),
                (int)e.getLong("budget"), e.getString("preferences"), e.getString("result"), e.getTimestamp("created").toString()));
        }
        plans.sort(Comparator.comparing(Plan::created).reversed());
        return plans.stream().limit(50).toList();
    }
    public record Plan(String id, String opponent, String venue, int fans, int budget, String preferences, String result, String created) {}
}
