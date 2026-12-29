package app.doneyet;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Public data only. No OAuth token, password, or private repository access. */
final class Developer {
  static final String GH = "github", LC = "user";

  static boolean git(JSONObject g) {
    return g.optBoolean("github");
  }

  static String provider(JSONObject g) {
    return git(g) ? GH : LC;
  }

  static String cache(String p) {
    return p.equals(GH) ? "commits" : "solved";
  }

  static String stamp(String p) {
    return p.equals(GH) ? "gitSynced" : "synced";
  }

  static String error(String p) {
    return p.equals(GH) ? "gitError" : "error";
  }

  static boolean stale(JSONObject s, String p) {
    return s.optBoolean(error(p)) || System.currentTimeMillis() - s.optLong(stamp(p)) > 1200000L;
  }

  static void account(JSONObject s, String provider, String name) throws JSONException {
    name = name.trim();
    if (!name.isEmpty()
        && !name.matches(
            provider.equals(GH) ? "[A-Za-z0-9][A-Za-z0-9-]{0,38}" : "[A-Za-z0-9_-]{1,50}"))
      throw new IllegalArgumentException("Check the public username");
    if (!s.optString(provider).equals(name)) {
      s.put(provider, name).put(cache(provider), new JSONObject()).put(error(provider), false);
      s.remove(stamp(provider));
    }
  }

  static int count(JSONObject s, String provider, String day) {
    JSONObject records = s.optJSONObject(cache(provider));
    JSONArray values = records == null ? null : records.optJSONArray(day);
    return values == null ? 0 : values.length();
  }

  static void merge(JSONObject s, String provider, JSONArray rows) throws Exception {
    JSONObject records = s.optJSONObject(cache(provider));
    if (records == null) records = new JSONObject();
    for (int i = 0; i < rows.length(); i++) {
      JSONObject item = rows.getJSONObject(i);
      boolean gh = GH.equals(provider);
      String key = item.getString(gh ? "sha" : "titleSlug");
      Instant when =
          gh
              ? Instant.parse(
                  item.getJSONObject("commit").getJSONObject("author").getString("date"))
              : Instant.ofEpochSecond(item.getLong("timestamp"));
      String date = when.atZone(ZoneId.systemDefault()).toLocalDate().toString();
      JSONArray list = records.optJSONArray(date);
      if (list == null) list = new JSONArray();
      boolean found = false;
      for (int j = 0; j < list.length(); j++) if (key.equals(list.getString(j))) found = true;
      if (!found) list.put(key);
      records.put(date, list);
    }
    s.put(cache(provider), records);
  }

  static String search(String name, LocalDate date) throws Exception {
    ZoneId zone = ZoneId.systemDefault();
    String range =
        date.atStartOfDay(zone).toInstant()
            + ".."
            + date.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1);
    return "https://api.github.com/search/commits?per_page=100&q="
        + URLEncoder.encode("author:" + name + " author-date:" + range, "UTF-8");
  }

  static JSONArray fetch(String provider, String name) throws Exception {
    boolean gh = GH.equals(provider);
    HttpURLConnection conn =
        (HttpURLConnection)
            new URL(gh ? search(name, LocalDate.now()) : "https://leetcode.com/graphql/")
                .openConnection();
    conn.setConnectTimeout(3000);
    conn.setReadTimeout(4000);
    conn.setRequestProperty("User-Agent", "DoneYet-Android/3.0");
    conn.setRequestProperty("Accept", gh ? "application/vnd.github+json" : "application/json");
    try {
      if (!gh) {
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Referer", "https://leetcode.com/");
        String query =
            "{matchedUser(username:\""
                + name
                + "\"){username} recentAcSubmissionList(username:\""
                + name
                + "\",limit:20){titleSlug timestamp}}";
        try (OutputStream out = conn.getOutputStream()) {
          out.write(new JSONObject().put("query", query).toString().getBytes("UTF-8"));
        }
      }
      try (Scanner scanner = new Scanner(conn.getInputStream(), "UTF-8")) {
        JSONObject result = new JSONObject(scanner.useDelimiter("\\A").next());
        if (gh) {
          if (result.optBoolean("incomplete_results"))
            throw new IOException("Partial GitHub response");
          return result.getJSONArray("items");
        }
        JSONObject data = result.getJSONObject("data");
        if (data.isNull("matchedUser")) throw new IOException("Unknown LeetCode profile");
        return data.getJSONArray("recentAcSubmissionList");
      }
    } finally {
      conn.disconnect();
    }
  }

  private static final ExecutorService pool = Executors.newFixedThreadPool(2);
  private static final Set<String> running = new HashSet<>();

  static boolean waiting(JSONObject s, String p) {
    synchronized (Store.class) {
      return running.contains(p + ":" + s.optString(p));
    }
  }

  static void sync(Context c, boolean force) {
    List<Future<?>> tasks = new ArrayList<>();
    try {
      synchronized (Store.class) {
        JSONObject s = Store.load(c);
        for (String provider : new String[] {LC, GH}) {
          String name = s.optString(provider);
          String key = provider + ":" + name;
          if (name.isEmpty()
              || (!force && System.currentTimeMillis() - s.optLong(stamp(provider)) < 300000)
              || !running.add(key)) continue;
          tasks.add(
              pool.submit(
                  () -> {
                    JSONArray result = null;
                    try {
                      result = fetch(provider, name);
                    } catch (Exception ignored) {
                    }
                    synchronized (Store.class) {
                      try {
                        JSONObject latest = Store.load(c);
                        if (!name.equals(latest.optString(provider))) return;
                        running.remove(key);
                        if (result != null) {
                          merge(latest, provider, result);
                          latest.put(stamp(provider), System.currentTimeMillis());
                        }
                        latest.put(error(provider), result == null);
                        Store.save(c, latest);
                      } catch (Exception e) {
                        android.util.Log.w("DoneYet", "Sync unavailable", e);
                      } finally {
                        running.remove(key);
                      }
                    }
                  }));
        }
      }
      long until = System.currentTimeMillis() + 7800;
      for (Future<?> task : tasks)
        task.get(Math.max(1, until - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
    } catch (Exception e) {
      android.util.Log.w("DoneYet", "Background sync interrupted", e);
    }
  }
}
